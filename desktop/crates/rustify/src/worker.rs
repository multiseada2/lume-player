//! Network and blocking work live outside the render loop. Each signed-in
//! session owns a separate channel, so a late reply cannot reach a new account.
use super::*;
use native::decode_canvas;
use std::sync::atomic::{AtomicBool, Ordering};

pub enum DownloadOutcome {
    Done(Box<OfflinePlaylist>),
    Cancelled,
    Failed(String),
}

#[derive(Clone, Debug)]
pub struct ExportSummary {
    pub saved: usize,
    pub failed: usize,
    pub last: String,
}

pub enum ExportOutcome {
    Done(ExportSummary),
    Cancelled,
    Failed(String),
}

pub enum Event {
    Outputs(Vec<(String, String)>),
    Account(String, String),
    YoutubeChannels(u64, Option<Vec<rustify_core::ytm::catalog::AccountChannel>>),
    YoutubeChannelChecked(u64, Option<rustify_core::ytm::session::WebAccount>),
    GuestPlaylistImported(Result<GuestPlaylist, ()>),
    GuestPlaylistExported(bool),
    Saved(String, u64, bool),
    Page(Route, u64, bool, u64, Result<Arc<Page>, &'static str>),
    /// `Err(true)` if the server does not have the picture. The bool is true
    /// when the bytes came from a local/disk cache and should show without a fade.
    Art(String, Result<(u32, u32, Vec<u8>, u32, Vec<u8>), bool>, bool),
    SearchMore(Route, SearchGroup, u64, Result<SearchData, &'static str>),
    Canvas(String, u64, Result<Option<canvas::CanvasInfo>, ()>),
    Movie(String, u64, Vec<Arc<Vec<u8>>>),
    History(Option<Vec<RecentItem>>),
    Changed(Result<Option<String>, &'static str>),
    Picked(Option<String>),
    Scanned(bool),
    Cache(Option<u64>),
    ArtistYear(String, Option<u32>),
    DjAccess(Option<bool>),
    Radio(String, String, u64, Result<Vec<Track>, &'static str>),
    LibraryFolder(String, u64, Result<Vec<LibraryItem>, &'static str>),
    Credits(String, Result<TrackCredits, &'static str>),
    Readings(String, Vec<rustify_core::readings::LineReading>),
    ConnectTracks(Vec<String>, Vec<Track>),
    DownloadProgress(String, String, usize, usize),
    DownloadDone(String, DownloadOutcome),
    ExportProgress(u64, String, usize, usize),
    ExportDone(u64, ExportOutcome),
    LocalAudioSaved(Result<String, String>),
    ProfileSaved(String, String, Result<(), ()>),
    PickedDownloadFolder(Option<String>),
    PickedCover(String, Option<String>),
}
#[derive(Clone)]
pub struct Jobs {
    pub api: ApiClient,
    pub ytm: rustify_core::YtmClient,
    pub service: Arc<std::sync::atomic::AtomicU8>,
    pub user: String,
    pub tx: mpsc::Sender<Event>,
    pub limit: Arc<tokio::sync::Semaphore>,
    pub tracks: Arc<std::sync::Mutex<HashMap<String, Track>>>,
    pub show_sort: Arc<std::sync::Mutex<HashMap<String, EpisodeSort>>>,
}
impl Jobs {
    pub fn fetch_youtube_channels(&self) {
        let jobs = self.clone();
        let generation = jobs.ytm.session.generation();
        tokio::spawn(async move {
            let result = tokio::time::timeout(Duration::from_secs(12),
                rustify_core::ytm::catalog::load_account_channels(&jobs.ytm)).await;
            jobs.send(Event::YoutubeChannels(generation, result.ok().and_then(Result::ok)));
        });
    }

    pub fn verify_youtube_channel(&self, channel: Option<String>) {
        let jobs = self.clone();
        let generation = jobs.ytm.session.generation();
        let candidate = jobs.ytm.session.account_for_channel(channel);
        tokio::spawn(async move {
            let verified = if let Some(account) = candidate {
                let result = tokio::time::timeout(Duration::from_secs(12),
                    rustify_core::ytm::catalog::verify_account_channel(&jobs.ytm, &account)).await;
                matches!(result, Ok(Ok(()))).then_some(account)
            } else { None };
            jobs.send(Event::YoutubeChannelChecked(generation, verified));
        });
    }

    pub fn is_ytm(&self) -> bool {
        self.service.load(Ordering::Relaxed) == MusicService::YouTubeMusic.code()
    }
    pub fn set_service(&self, service: MusicService) {
        self.service.store(service.code(), Ordering::Relaxed);
    }
    fn remember_tracks(&self, tracks: &[Track]) {
        if let Ok(mut map) = self.tracks.lock() {
            for t in tracks {
                if !t.uri.is_empty() {
                    map.insert(t.uri.clone(), t.clone());
                }
            }
        }
    }
    pub fn send(&self, event: Event) {
        let _ = self.tx.send(event);
    }
    pub fn import_guest_playlist(&self) {
        let jobs = self.clone();
        tokio::task::spawn_blocking(move || {
            use std::io::Read;
            let Some(path) = native::pick_json() else { return };
            let read = || -> Option<GuestPlaylist> {
                let mut bytes = Vec::new();
                std::fs::File::open(path).ok()?.take(4 * 1024 * 1024 + 1).read_to_end(&mut bytes).ok()?;
                if bytes.len() > 4 * 1024 * 1024 {
                    return None;
                }
                let mut playlist: GuestPlaylist = serde_json::from_slice(&bytes).ok()?;
                playlist.name = playlist.name.trim().chars().take(100).collect();
                playlist.tracks.retain_mut(|track| {
                    if let Some(local) = local_files::track_for_uri(&track.uri) {
                        *track = local;
                        return true;
                    }
                    track.playable && rustify_core::ytm::ytm_kind(&track.uri) == Some("track")
                        && rustify_core::ytm::ytm_id(&track.uri).is_some_and(|id| {
                            id.len() == 11 && id.bytes().all(|b| b.is_ascii_alphanumeric() || b"-_".contains(&b))
                        })
                });
                (!playlist.name.is_empty() && !playlist.tracks.is_empty()).then_some(playlist)
            };
            jobs.send(Event::GuestPlaylistImported(read().ok_or(())));
        });
    }

    pub fn export_guest_playlist(&self, playlist: GuestPlaylist) {
        let jobs = self.clone();
        tokio::task::spawn_blocking(move || {
            use std::io::Write;
            let Some(folder) = native::pick_folder() else { return };
            let result = (|| {
                let bytes = serde_json::to_vec_pretty(&playlist)?;
                let filename = format!("Lume-{}.json", uuid::Uuid::new_v4());
                let mut file = std::fs::OpenOptions::new().write(true).create_new(true)
                    .open(std::path::Path::new(&folder).join(filename))?;
                file.write_all(&bytes)
            })();
            jobs.send(Event::GuestPlaylistExported(result.is_ok()));
        });
    }

    /// Changes the display name of the signed-in listener.
    pub fn set_profile_name(&self, username: String, name: String) {
        let j = self.clone();
        tokio::spawn(async move {
            let sp = SpClient::new(j.api.clone());
            let res = sp.edit_profile_name(&username, &name).await.map_err(|_| ());
            j.send(Event::ProfileSaved(username, name, res));
        });
    }
    pub fn episode_sort(&self, uri: &str) -> EpisodeSort {
        self.show_sort
            .lock()
            .ok()
            .and_then(|sorts| sorts.get(uri).copied())
            .unwrap_or_default()
    }
    pub fn dj_access(&self) {
        let j = self.clone();
        tokio::spawn(async move {
            let available = rustify_core::dj::available(&j.api).await;
            j.send(Event::DjAccess(available))
        });
    }
    pub fn artist_year(&self, uri: String, total: u64) {
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let year = rustify_core::catalog::load_artist_first_year(&pf, &uri, total).await;
            j.send(Event::ArtistYear(uri, year));
        });
    }
    pub fn load(&self, r: Route, id: u64) {
        let j = self.clone();
        let is_ytm = self.is_ytm();
        let generation = self.ytm.session.generation();
        if r == Route::Profile && !is_ytm {
            let profile = self.clone();
            tokio::spawn(async move {
                if let Ok((plan, market)) = actions::account_summary(&profile.api).await {
                    profile.send(Event::Account(plan, market))
                }
            });
        }
        tokio::spawn(async move {
            let data = tokio::time::timeout(Duration::from_secs(40), j.fetch_for(&r, is_ytm))
                .await
                .map_err(|_| tr("Request timed out. Try again."))
                .and_then(|x| x.map(Arc::new).map_err(|e| if is_ytm { youtube_error(&e.to_string()) } else { friendly(&e.to_string()) }));
            j.send(Event::Page(r, id, is_ytm, generation, data));
        });
    }
    pub fn search_more(&self, r: Route, query: String, group: SearchGroup, offset: u64) {
        if self.is_ytm() {
            return;
        }
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let data = tokio::time::timeout(
                Duration::from_secs(40),
                load_search_page(&pf, &query, group, offset),
            )
            .await
            .map_err(|_| tr("Request timed out. Try again."))
            .and_then(|x| x.map_err(|e| friendly(&e.to_string())));
            j.send(Event::SearchMore(r, group, offset, data));
        });
    }
    pub(crate) async fn fetch(&self, r: &Route) -> Result<Page, SpotifyError> {
        self.fetch_for(r, self.is_ytm()).await
    }

    async fn fetch_for(&self, r: &Route, is_ytm: bool) -> Result<Page, SpotifyError> {
        #[cfg(feature = "lab")]
        if let Some(page) = lab::fixture::page(r).await {
            return page.map(|mut page| {
                if let Page::Show(show, tracks) = &mut page {
                    if show.show.is_podcast && self.episode_sort(&show.show.uri) == EpisodeSort::Newest {
                        show.episodes.reverse();
                        tracks.reverse();
                    }
                }
                page
            });
        }
        match self.fetch_online(r, is_ytm).await {
            Ok(page) => Ok(page),
            Err(e) => {
                let offline = OfflineManifest::load_default();
                match r {
                    Route::Item(u, _) => offline
                        .get(u)
                        .map(|p| match p.kind {
                            OfflineKind::Album => Page::Album(p.to_album()),
                            OfflineKind::Playlist => Page::List(p.to_page()),
                        })
                        .ok_or(e),
                    Route::Library(f) if f.is_empty() && !offline.is_empty() => {
                        Ok(Page::Library(offline.library()))
                    }
                    _ => Err(e),
                }
            }
        }
    }

    async fn fetch_online(&self, r: &Route, is_ytm: bool) -> Result<Page, SpotifyError> {
        use rustify_core::ytm;
        let api = &self.api;
        let pf = Pathfinder::new(api.clone());
        let sp = SpClient::new(api.clone());
        let user = (!self.user.is_empty()).then_some(self.user.as_str());
        Ok(match r {
            Route::Home(f) if is_ytm => {
                let home = ytm::catalog::load_home(&self.ytm, f).await?;
                for sec in &home.sections {
                    for c in &sec.cards {
                        if let Some(t) = &c.track {
                            self.remember_tracks(std::slice::from_ref(t));
                        }
                    }
                }
                Page::Home(home)
            }
            Route::Home(f) => Page::Home(load_home(&pf, f).await?),
            Route::Search(q) if is_ytm && q.is_empty() => {
                Page::Browse(ytm::catalog::load_browse(&self.ytm).await?)
            }
            Route::Search(q) if is_ytm => {
                let data = ytm::catalog::load_search(&self.ytm, q).await?;
                self.remember_tracks(&data.tracks);
                if let Some(TopResult::Track(t)) = &data.top {
                    self.remember_tracks(std::slice::from_ref(t));
                }
                Page::Search(data)
            }
            Route::Search(q) if q.is_empty() => Page::Browse(load_browse(&pf).await?),
            Route::Search(q) => {
                Page::Search(load_search(&pf, q).await?)
            }
            Route::Library(_) if is_ytm => Page::Library(ytm::catalog::load_account_library(&self.ytm).await?),
            Route::Library(f) => Page::Library(if f.is_empty() {
                load_library_v3(&pf, user).await?
            } else {
                load_library_folder(&pf, user, Some(f)).await?
            }),
            Route::Item(u, _) if ytm::is_ytm_uri(u) => match ytm::ytm_kind(u) {
                Some("album") => {
                    let album = ytm::catalog::load_album(&self.ytm, u).await?;
                    self.remember_tracks(&album.tracks);
                    Page::Album(album)
                }
                Some("artist") => {
                    let artist = ytm::catalog::load_artist(&self.ytm, u).await?;
                    self.remember_tracks(&artist.top_tracks);
                    Page::Artist(artist)
                }
                Some("track") => {
                    let track = ytm::catalog::load_track(&self.ytm, u).await?;
                    self.remember_tracks(std::slice::from_ref(&track));
                    Page::Track(track)
                }
                Some("mood") => {
                    let params = ytm::ytm_id(u).unwrap_or_default();
                    let (title, cards) = ytm::catalog::load_mood_cards(&self.ytm, params).await?;
                    Page::Cards(CardPage {
                        title,
                        subtitle: "YouTube Music".into(),
                        cards,
                    })
                }
                _ => {
                    let pl = ytm::catalog::load_playlist(&self.ytm, u).await?;
                    self.remember_tracks(&pl.tracks);
                    Page::List(pl)
                }
            },
            Route::Item(u, offset) => match u.split(':').nth(1) {
                Some("album") => Page::Album(load_album(&pf, u).await?),
                Some("artist") => Page::Artist(load_artist(&pf, u).await?),
                Some("show") => {
                    let p = match self.episode_sort(u) {
                        EpisodeSort::Oldest => podcast::load_show_oldest(&pf, u, *offset, 40).await?,
                        EpisodeSort::Newest => podcast::load_show(&pf, u, *offset, 40).await?,
                    };
                    let tracks = p.episodes.iter().map(|e| e.as_track()).collect();
                    Page::Show(p, tracks)
                }
                Some("episode") => Page::Episode(podcast::load_episode(&pf, u).await?),
                Some("track") => Page::Track(load_track(&pf, u).await?),
                Some("collection") if u == LIKED => {
                    Page::List(load_liked_songs_for(&sp, api, user).await?)
                }
                _ => Page::List(load_playlist_for(&sp, api, u, user).await?),
            },
            Route::User(u) => {
                let (profile, follow) = tokio::join!(
                    load_user_profile(&sp, u),
                    actions::is_following_users(api, std::slice::from_ref(u))
                );
                let mut profile = profile?;
                if let Ok(f) = follow {
                    if let Some((_, on)) = f.first() {
                        profile.is_following = *on;
                    }
                }
                if profile.is_current_user {
                    if let Ok(top) = load_user_top_artists(&pf, 10).await {
                        profile.top_artists = top;
                    }
                }
                Page::User(profile)
            }
            Route::Recents(_) if is_ytm => Page::Recent(RecentsPage::default()),
            Route::Recents(n) => Page::Recent(load_recents(&pf, *n, 50).await?),
            Route::Profile | Route::Settings if is_ytm => {
                profile_page(ytm::catalog::load_account_profile(&self.ytm).await?, "youtube")
            }
            Route::Profile | Route::Settings => profile_page(actions::load_profile(api).await?, "spotify"),
            Route::Files => Page::Files(
                tokio::task::spawn_blocking(local_files::all_tracks)
                    .await
                    .unwrap_or_default(),
            ),
            Route::Lyrics(u) if ytm::is_ytm_uri(u) => {
                let known = self.tracks.lock().ok().and_then(|m| m.get(u).cloned());
                Page::Lyrics(ytm::lyrics::load_ytm_lyrics(&self.ytm, known.as_ref(), u).await?)
            }
            Route::Lyrics(u) => Page::Lyrics(lyrics::load_lyrics(api, u).await?),
            Route::Cards(_) => {
                return Err(SpotifyError::Status {
                    status: 200,
                    body: "card pages are local".into(),
                });
            }
        })
    }
    /// `full` keeps up to 1280 pixels instead of [`COVER_PX`].
    pub fn image(&self, url: String, avatar: bool, full: bool) {
        self.image_job(url, avatar, full, false);
    }

    pub fn priority_cover(&self, url: String, full: bool) {
        self.image_job(url, false, full, true);
    }

    fn image_job(&self, url: String, avatar: bool, full: bool, priority: bool) {
        static NOW_PLAYING_COVERS: tokio::sync::Semaphore = tokio::sync::Semaphore::const_new(2);

        fn local_cover_bytes(url: &str) -> Option<Vec<u8>> {
            use std::path::Component;
            let raw = url.strip_prefix("rustify-cover:")?;
            let path = PathBuf::from(raw);
            let covers = rustify_core::user_data::data_dir().join("covers");
            if !path.is_absolute()
                || !path.starts_with(&covers)
                || path.components().any(|c| c == Component::ParentDir)
            {
                return None;
            }
            let meta = std::fs::symlink_metadata(&path).ok()?;
            if !meta.file_type().is_file() || meta.len() > 8 * 1024 * 1024 {
                return None;
            }
            std::fs::read(&path).ok()
        }
        let j = self.clone();
        tokio::spawn(async move {
            // The profile photo has its own slot, even while Home is fetching covers.
            let _slot = if avatar {
                None
            } else {
                let lane = if priority { &NOW_PLAYING_COVERS } else { j.limit.as_ref() };
                let Ok(slot) = lane.acquire().await else {
                    return;
                };
                Some(slot)
            };
            let (data, gone, cached) = if let Some(bytes) = local_cover_bytes(&url) {
                (Some(bytes), false, true)
            } else if let Some(bytes) = cover_cache::load(&url) {
                (Some(bytes), false, true)
            } else {
                let data = tokio::time::timeout(
                    Duration::from_secs(14),
                    j.api
                        .get_public_image(&url),
                )
                .await;
                let gone = matches!(&data, Ok(Err(SpotifyError::Status { status: 404, .. })));
                let data = data.ok().and_then(Result::ok);
                if let Some(bytes) = &data {
                    cover_cache::store(&url, bytes);
                }
                #[cfg(feature = "lab")]
                let data = data.or_else(|| lab::fixture::image(&url));
                (data, gone, false)
            };
            let img = tokio::task::spawn_blocking(move || {
                let data = data?;
                if data.len() > 8 * 1024 * 1024 { return None; }
                let mut reader = image::ImageReader::new(std::io::Cursor::new(&data)).with_guessed_format().ok()?;
                let mut limits = image::Limits::default();
                limits.max_image_width = Some(8192);
                limits.max_image_height = Some(8192);
                limits.max_alloc = Some(64 * 1024 * 1024);
                reader.limits(limits);
                let img = reader.decode().ok()?;
                drop(data);
                let avg = img.thumbnail_exact(1, 1).to_rgb8().get_pixel(0, 0).0;
                let mut backdrop = img.thumbnail_exact(80, 80).blur(3.2).to_rgba8().into_raw();
                // Lift dark covers and preserve the original hue under the contrast scrim.
                for px in backdrop.chunks_exact_mut(4) {
                    let l = (px[0] as f32 + px[1] as f32 + px[2] as f32) / 3.;
                    for c in &mut px[..3] {
                        *c = (l * 1.12 + (*c as f32 - l) * 1.62).clamp(0., 255.) as u8
                    }
                }
                // The big player at a scale of 2. Larger originals only cost memory.
                let most = if full { 1280 } else { COVER_PX };
                let img = if img.width().max(img.height()) > most {
                    img.resize(most, most, image::imageops::FilterType::Lanczos3)
                } else {
                    img
                };
                Some((
                    img.width(),
                    img.height(),
                    img.into_rgba8().into_raw(),
                    u32::from_be_bytes([0, avg[0], avg[1], avg[2]]),
                    backdrop,
                ))
            })
            .await
            .ok()
            .flatten();
            j.send(Event::Art(url, img.ok_or(gone), cached));
        });
    }
    pub fn tempos(&self, uris: Vec<String>, tx: mpsc::Sender<mixer::Loaded>) {
        let sp = SpClient::new(self.api.clone());
        tokio::spawn(async move {
            #[cfg(feature = "lab")]
            if lab::fixture::active() {
                let _ = tx.send(mixer::Loaded::Tempos(Some(lab::fixture::tempos(&uris))));
                return;
            }
            // What has arrived stays, also when a later request of a long list fails.
            for batch in uris.chunks(rustify_core::mix::TEMPO_BATCH) {
                let tempos = sp.tempos(batch).await.ok();
                let failed = tempos.is_none();
                let _ = tx.send(mixer::Loaded::Tempos(tempos));
                if failed {
                    break;
                }
            }
        });
    }
    pub fn grid(&self, uri: String, tx: mpsc::Sender<mixer::Loaded>) {
        let sp = SpClient::new(self.api.clone());
        tokio::spawn(async move {
            #[cfg(feature = "lab")]
            if lab::fixture::active() {
                let grid = lab::fixture::grid(&uri);
                let _ = tx.send(mixer::Loaded::Grid(uri, Some(grid)));
                return;
            }
            let grid = sp.grid(&uri).await.ok();
            let _ = tx.send(mixer::Loaded::Grid(uri, grid));
        });
    }
    pub fn outputs(&self) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || j.send(Event::Outputs(Player::outputs())));
    }
    pub fn scan(&self, dirs: Vec<String>) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || {
            let paths: Vec<_> = dirs.into_iter().map(PathBuf::from).collect();
            let done = local_files::scan_and_register(&paths);
            j.send(Event::Scanned(done.is_ok_and(|(_, missed)| missed.is_none())));
        });
    }
    pub fn pick_folder(&self) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || j.send(Event::Picked(native::pick_folder())));
    }
    pub fn pick_download_folder(&self) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || j.send(Event::PickedDownloadFolder(native::pick_folder())));
    }
    pub fn pick_cover(&self, playlist: String) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || j.send(Event::PickedCover(playlist, native::pick_image())));
    }
    pub fn export_tracks(
        &self,
        id: u64,
        tracks: Vec<Track>,
        folder: String,
        cancel: Arc<AtomicBool>,
        quality: AudioQuality,
    ) {
        let j = self.clone();
        tokio::spawn(async move {
            let result = export_tracks_job(&j, id, tracks, &folder, &cancel, quality).await;
            j.send(Event::ExportDone(id, result));
        });
    }
    pub fn cache(&self, clear: bool) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || {
            let cache = AudioCache::default_dir();
            let res = (|| -> std::io::Result<u64> {
                let mut bytes = 0;
                if cache.dir().is_dir() {
                    for entry in std::fs::read_dir(cache.dir())? {
                        let entry = entry?;
                        let p = entry.path();
                        if !entry.file_type()?.is_file()
                            || p.extension().and_then(|x| x.to_str()) != Some("ogg")
                            || !p.with_extension("fmt").is_file()
                        {
                            continue;
                        }
                        if clear {
                            std::fs::remove_file(&p)?;
                            std::fs::remove_file(p.with_extension("fmt"))?
                        } else {
                            bytes += entry.metadata()?.len()
                        }
                    }
                }
                if clear {
                    cover_cache::clear()?;
                } else if let Ok(cover_bytes) = cover_cache::bytes() {
                    bytes = bytes.saturating_add(cover_bytes);
                }
                Ok(bytes)
            })();
            j.send(Event::Cache(res.ok()))
        });
    }
    pub fn history(&self) {
        if self.is_ytm() && self.user.is_empty() {
            self.send(Event::History(Some(Vec::new())));
            return;
        }
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let searches = tokio::time::timeout(Duration::from_secs(40), load_recent_searches(&pf))
                .await
                .ok()
                .and_then(Result::ok);
            j.send(Event::History(searches));
        });
    }
    pub fn remove_recent_searches(&self, uris: Vec<String>) {
        if self.is_ytm() && self.user.is_empty() {
            return;
        }
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let _ = remove_recent_searches(&pf, &uris).await;
        });
    }
    pub fn save_recent_search(&self, uri: String) {
        if self.is_ytm() || rustify_core::ytm::is_ytm_uri(&uri) {
            return;
        }
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let _ = save_recent_searches(&pf, &[uri]).await;
        });
    }
    pub fn radio(&self, label: String, context: String, seed: String, request: u64) {
        let j = self.clone();
        tokio::spawn(async move {
            if rustify_core::ytm::is_ytm_uri(&context) || rustify_core::ytm::is_ytm_uri(&seed) {
                let target = if !seed.is_empty() { seed } else { context.clone() };
                let result = rustify_core::ytm::catalog::load_radio(&j.ytm, &target, 25)
                    .await
                    .map_err(|_| tr("Couldn't start radio. Try again."));
                j.send(Event::Radio(label, context, request, result));
                return;
            }
            let sp = SpClient::new(j.api.clone());
            let pf = Pathfinder::new(j.api.clone());
            let mut seed = seed;
            if seed.is_empty() && context.starts_with("spotify:artist:") {
                if let Ok(artist) = load_artist(&pf, &context).await {
                    seed = artist
                        .top_tracks
                        .first()
                        .map(|t| t.uri.clone())
                        .unwrap_or_default();
                }
            }
            if seed.is_empty() {
                seed = context.clone();
            }
            let result = load_autoplay(&sp, &j.api, &context, &seed)
                .await
                .map_err(|_| tr("Couldn't start radio. Try again."));
            j.send(Event::Radio(label, context, request, result));
        });
    }
    pub fn library_folder(&self, folder: String, request: u64) {
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let user = (!j.user.is_empty()).then_some(j.user.as_str());
            let result = tokio::time::timeout(
                Duration::from_secs(40),
                load_library_folder(&pf, user, Some(&folder)),
            )
            .await
            .map_err(|_| tr("Request timed out. Try again."))
            .and_then(|x| {
                x.map(|library| library.items)
                    .map_err(|_| tr("Couldn't load this folder."))
            });
            j.send(Event::LibraryFolder(folder, request, result));
        });
    }
    pub fn readings(&self, uri: String, lines: Vec<String>) {
        let j = self.clone();
        tokio::task::spawn_blocking(move || j.send(Event::Readings(uri, rustify_core::readings::read(&lines))));
    }
    pub fn credits(&self, uri: String) {
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let result = tokio::time::timeout(
                Duration::from_secs(40),
                load_track_credits(&pf, &uri),
            )
            .await
            .map_err(|_| tr("Request timed out. Try again."))
            .and_then(|x| x.map_err(|_| tr("Couldn't load credits.")));
            j.send(Event::Credits(uri, result));
        });
    }
    pub fn connect_tracks(&self, uris: Vec<String>) {
        let j = self.clone();
        tokio::spawn(async move {
            let mut out = Vec::new();
            let tracks: Vec<String> = uris
                .iter()
                .filter(|u| u.starts_with("spotify:track:"))
                .cloned()
                .collect();
            if !tracks.is_empty() {
                out.extend(
                    load_tracks(&j.api, &tracks)
                        .await
                        .into_iter()
                        .filter(|t| t.playable && t.title != "Unavailable track"),
                );
            }
            let pf = Pathfinder::new(j.api.clone());
            for uri in uris.iter().filter(|u| u.starts_with("spotify:episode:")) {
                if let Ok(ep) = podcast::load_episode(&pf, uri).await {
                    out.push(ep.as_track());
                }
            }
            if let Ok(mut cache) = j.tracks.lock() {
                for track in &out {
                    cache.insert(track.uri.clone(), track.clone());
                }
            }
            j.send(Event::ConnectTracks(uris, out));
        });
    }
    pub fn canvas_meta(&self, u: String, token: u64) -> tokio::task::JoinHandle<()> {
        let j = self.clone();
        tokio::spawn(async move {
            let pf = Pathfinder::new(j.api.clone());
            let result = canvas::load_canvas(&pf, &u).await.map_err(|_| ());
            j.send(Event::Canvas(u, token, result));
        })
    }
    #[cfg(windows)]
    pub fn youtube_motion(&self, track: Track, token: u64) -> tokio::task::JoinHandle<()> {
        let jobs = self.clone();
        tokio::spawn(async move {
            let uri = track.uri.clone();
            let artwork = async {
                let album = if let Some(album) = track.album {
                    Some(album)
                } else {
                    rustify_core::ytm::catalog::load_track(&jobs.ytm, &uri).await.ok()?.album
                }?;
                let artist = track.artists.first().map(|artist| artist.name.as_str())
                    .unwrap_or(track.artist_names.as_str());
                let bytes = crate::apple_motion::album_art(&album.name, artist).await?;
                tokio::task::spawn_blocking(move || native::decode_artwork_video(bytes, VW))
                    .await.ok()?
            };
            let frames = tokio::time::timeout(Duration::from_secs(12), artwork)
                .await.ok().flatten().unwrap_or_default();
            jobs.send(Event::Movie(uri, token, frames));
        })
    }

    pub fn movie(
        &self,
        u: String,
        info: canvas::CanvasInfo,
        token: u64,
    ) -> tokio::task::JoinHandle<()> {
        let j = self.clone();
        tokio::spawn(async move {
            let frames = async {
                let bytes = canvas::download_canvas(&j.api, &info).await.ok()?;
                if bytes.len() > 24 * 1024 * 1024 {
                    return None;
                }
                tokio::task::spawn_blocking(move || decode_canvas(bytes))
                    .await
                    .ok()?
            }
            .await
            .unwrap_or_default();
            j.send(Event::Movie(u, token, frames));
        })
    }
    pub fn download_playlist(
        &self,
        uri: String,
        snapshot: Option<OfflinePlaylist>,
        cancel: Arc<AtomicBool>,
        quality: AudioQuality,
    ) {
        let j = self.clone();
        tokio::spawn(async move {
            let cache = AudioCache::default_dir();
            let result = download_playlist_job(&j, &uri, snapshot, &cache, &cancel, quality).await;
            if matches!(result, DownloadOutcome::Cancelled | DownloadOutcome::Failed(_)) {
                OfflineManifest::cleanup_unsaved(&OfflineManifest::default_path(), &cache);
            }
            j.send(Event::DownloadDone(uri, result));
        });
    }
}

async fn wait_or_cancel<F: std::future::Future>(
    fut: F,
    cancel: &AtomicBool,
) -> Option<F::Output> {
    tokio::pin!(fut);
    loop {
        if cancel.load(Ordering::Relaxed) {
            return None;
        }
        tokio::select! {
            out = &mut fut => return Some(out),
            _ = tokio::time::sleep(Duration::from_millis(120)) => {}
        }
    }
}

async fn download_playlist_job(
    j: &Jobs,
    uri: &str,
    snapshot: Option<OfflinePlaylist>,
    cache: &AudioCache,
    cancel: &AtomicBool,
    quality: AudioQuality,
) -> DownloadOutcome {
    let playlist = match snapshot {
        Some(p) => p,
        None => {
            let sp = SpClient::new(j.api.clone()).with_quality(quality);
            let viewer = (!j.user.is_empty()).then_some(j.user.as_str());
            let loaded = wait_or_cancel(
                async {
                    if uri.starts_with("spotify:album:") {
                        let pf = Pathfinder::new(j.api.clone());
                        load_album(&pf, uri).await.map(|a| OfflinePlaylist::from_album(&a))
                    } else if uri == LIKED {
                        load_liked_songs_for(&sp, &j.api, viewer).await.map(|p| OfflinePlaylist::from(&p))
                    } else {
                        load_playlist_for(&sp, &j.api, uri, viewer).await.map(|p| OfflinePlaylist::from(&p))
                    }
                },
                cancel,
            )
            .await;
            match loaded {
                None => return DownloadOutcome::Cancelled,
                Some(Ok(page)) => page,
                Some(Err(e)) => return DownloadOutcome::Failed(download_error(&e)),
            }
        }
    };
    if cancel.load(Ordering::Relaxed) {
        return DownloadOutcome::Cancelled;
    }
    let uris = playlist.download_uris();
    if uris.is_empty() {
        return DownloadOutcome::Failed(tr("No playable tracks to download.").into());
    }
    let total = uris.len();
    j.send(Event::DownloadProgress(
        playlist.uri.clone(),
        playlist.title.clone(),
        0,
        total,
    ));
    let sp = SpClient::new(j.api.clone()).with_quality(quality);
    for (idx, track_uri) in uris.iter().enumerate() {
        if cancel.load(Ordering::Relaxed) {
            return DownloadOutcome::Cancelled;
        }
        if !cache.is_pinned(track_uri) {
            let result = wait_or_cancel(download_track(&sp, cache, track_uri), cancel).await;
            match result {
                None => return DownloadOutcome::Cancelled,
                Some(Err(e)) => {
                    if cancel.load(Ordering::Relaxed) {
                        return DownloadOutcome::Cancelled;
                    }
                    return DownloadOutcome::Failed(download_error(&e));
                }
                Some(Ok(())) => {}
            }
        }
        j.send(Event::DownloadProgress(
            playlist.uri.clone(),
            playlist.title.clone(),
            idx + 1,
            total,
        ));
    }
    if cancel.load(Ordering::Relaxed) {
        return DownloadOutcome::Cancelled;
    }
    DownloadOutcome::Done(Box::new(playlist))
}

async fn export_tracks_job(
    j: &Jobs,
    id: u64,
    tracks: Vec<Track>,
    folder: &str,
    cancel: &AtomicBool,
    quality: AudioQuality,
) -> ExportOutcome {
    let dir = PathBuf::from(folder);
    if let Err(e) = std::fs::create_dir_all(&dir) {
        return ExportOutcome::Failed(tf(
            "Couldn't create the download folder: {error}",
            &[("error", &e.to_string())],
        ));
    }
    let sp = SpClient::new(j.api.clone()).with_quality(quality);
    let cache = AudioCache::default_dir();
    let total = tracks.len();
    let mut saved = 0usize;
    let mut failed = 0usize;
    let mut last_error = None;
    let mut last_saved = String::new();
    let first = tracks.first().map_or_else(String::new, |t| t.title.clone());
    j.send(Event::ExportProgress(id, first, 0, total));
    for (idx, track) in tracks.into_iter().enumerate() {
        if cancel.load(Ordering::Relaxed) {
            return ExportOutcome::Cancelled;
        }
        let title = track.title.clone();
        if idx > 0 {
            j.send(Event::ExportProgress(id, title.clone(), idx, total));
        }
        match wait_or_cancel(export_track(&sp, &cache, &track, &dir), cancel).await {
            None => return ExportOutcome::Cancelled,
            Some(Ok(_)) => {
                saved += 1;
                last_saved = title.clone();
            }
            Some(Err(e)) => {
                failed += 1;
                if last_error.is_none() {
                    last_error = Some(export_error(&e));
                }
            }
        }
        j.send(Event::ExportProgress(id, title, idx + 1, total));
    }
    if saved == 0 && failed > 0 {
        ExportOutcome::Failed(last_error.unwrap_or_else(|| {
            tr("Couldn't download this track. Check your connection and try again.").into()
        }))
    } else {
        ExportOutcome::Done(ExportSummary {
            saved,
            failed,
            last: last_saved,
        })
    }
}

async fn export_track(
    sp: &SpClient,
    cache: &AudioCache,
    track: &Track,
    dir: &std::path::Path,
) -> Result<PathBuf, SpotifyError> {
    if !track.playable
        || track.uri.is_empty()
        || !track.uri.starts_with("spotify:")
        || rustify_core::local_files::is_local_uri(&track.uri)
    {
        return Err(SpotifyError::Io(std::io::Error::new(
            std::io::ErrorKind::InvalidInput,
            "track is not downloadable",
        )));
    }
    let resolved = sp
        .resolved_track_uri(&track.uri)
        .await
        .unwrap_or_else(|| track.uri.clone());
    let cached = cache
        .get(&track.uri)
        .or_else(|| (resolved != track.uri).then(|| cache.get(&resolved)).flatten());
    let (format, data) = match cached {
        Some(v) => v,
        None => sp.fetch_decrypted_ogg(&resolved).await?,
    };
    let data = rustify_core::downloads::playable_ogg(&data);
    let path = rustify_core::downloads::export_file_path(dir, track, format);
    let ext = rustify_core::downloads::audio_extension(format);
    let tmp = path.with_extension(format!("{ext}.part"));
    std::fs::write(&tmp, data)?;
    if let Err(e) = std::fs::rename(&tmp, &path) {
        let _ = std::fs::remove_file(&tmp);
        return Err(e.into());
    }
    Ok(path)
}

fn export_error(e: &SpotifyError) -> String {
    let s = e.to_string();
    if s.contains("http status 429") || s.contains("rate-limited") {
        tr("Spotify rate limit reached. Wait a minute and try again.").into()
    } else if s.contains("http status 403") {
        tr("Some tracks can't be downloaded on your account.").into()
    } else {
        tr("Couldn't download this track. Check your connection and try again.").into()
    }
}

async fn download_track(
    sp: &SpClient,
    cache: &AudioCache,
    track_uri: &str,
) -> Result<(), SpotifyError> {
    let resolved = sp
        .resolved_track_uri(track_uri)
        .await
        .unwrap_or_else(|| track_uri.to_string());
    if let Some((format, data)) = cache.get(track_uri) {
        return cache.put_pinned(track_uri, format, rustify_core::downloads::playable_ogg(&data));
    }
    if resolved != track_uri {
        if let Some((format, data)) = cache.get(&resolved) {
            return cache.put_pinned(track_uri, format, rustify_core::downloads::playable_ogg(&data));
        }
    }
    let (format, data) = sp.fetch_decrypted_ogg(&resolved).await?;
    cache.put_pinned(track_uri, format, rustify_core::downloads::playable_ogg(&data))
}

fn download_error(e: &SpotifyError) -> String {
    let s = e.to_string();
    if s.contains("http status 429") || s.contains("rate-limited") {
        tr("Spotify rate limit reached. Wait a minute and try again.").into()
    } else if s.contains("http status 403") {
        tr("Some tracks can’t be downloaded on your account.").into()
    } else {
        tr("Couldn't download this playlist. Check your connection and try again.").into()
    }
}

// Only short public Canvas clips. No audio, network protocols or persistent files.
// Native NV12 uploads reuse one GPU texture for the whole loop.
pub const VW: u32 = 288;
pub const VH: u32 = 512;
pub const FPS: f64 = 20.;

/// Fragments namespace the artwork cache by service and account. HTTP requests never send fragments.
fn profile_page(mut profile: actions::UserProfile, service: &str) -> Page {
    use std::hash::{Hash, Hasher};
    let mut identity = std::collections::hash_map::DefaultHasher::new();
    (service, &profile.username, &profile.account_id).hash(&mut identity);
    let namespace = format!("lume-profile-{:016x}", identity.finish());
    for source in &mut profile.avatar.sources {
        if let Ok(mut url) = reqwest::Url::parse(&source.url) {
            url.set_fragment(Some(&namespace));
            source.url = url.to_string();
        }
    }
    Page::Profile(profile)
}

#[cfg(test)]
mod profile_tests {
    use super::*;
    #[test]
    fn avatar_cache_is_separate_for_accounts_and_services() {
        let key = |service: &str, account: &str| {
            let Page::Profile(profile) = profile_page(actions::UserProfile {
                username: account.into(), avatar: ImageSet { sources: vec![ImageSource { url: "https://yt3.googleusercontent.com/avatar".into(), ..Default::default() }] }, ..Default::default()
            },service) else { unreachable!() };
            profile.avatar.sources[0].url.clone()
        };
        assert_ne!(key("youtube","A"),key("youtube","B"));
        assert_ne!(key("youtube","A"),key("spotify","A"));
        let mut url=reqwest::Url::parse(&key("youtube","A")).unwrap();
        url.set_fragment(None);
        assert_eq!(url.as_str(),"https://yt3.googleusercontent.com/avatar");
    }
}
