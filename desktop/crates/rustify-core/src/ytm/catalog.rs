//! YouTube Music catalog parsers (Home, Moods/Browse, Search, Album, Playlist,
//! Artist, Track, Radio), ported from ytm-rs and mapped directly into
//! `rustify_core::catalog` types so both services render identically.

use crate::catalog::{
    AlbumPage, AlbumRef, ArtistPage, ArtistRef, BrowseCard, Card, EntityKind, HomeChip, HomeData,
    HomeSection, ImageSet, ImageSource, PlaylistPage, SearchData, TopResult, Track,
};
use crate::error::SpotifyError;
use crate::ytm::{album_uri, artist_uri, mood_uri, playlist_uri, track_uri, ytm_id, YtmClient};
use serde_json::{json, Value};

const FILTER_SONGS: &str = "EgWKAQIIAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D";
const FILTER_ALBUMS: &str = "EgWKAQIYAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D";
const FILTER_ARTISTS: &str = "EgWKAQIgAWoQEAMQBBAJEAoQBRAREBAQFQ%3D%3D";
const FILTER_PLAYLISTS: &str = "EgeKAQQoADgBahIQAxAEEAkQDhAKEAUQERAQEBU%3D";

fn ytm_err(msg: impl Into<String>) -> SpotifyError {
    SpotifyError::Io(std::io::Error::other(msg.into()))
}

fn is_video(endpoint: &Value) -> bool {
    matches!(
        endpoint["watchEndpoint"]["watchEndpointMusicSupportedConfigs"]
            ["watchEndpointMusicConfig"]["musicVideoType"].as_str(),
        Some("MUSIC_VIDEO_TYPE_OMV" | "MUSIC_VIDEO_TYPE_UGC" | "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC")
    )
}

#[cfg(test)]
#[test]
fn renders_watch_link_for_video_metadata_only() {
    let endpoint = |kind| json!({
        "watchEndpoint": {
            "videoId": "clip-id_123",
            "watchEndpointMusicSupportedConfigs": {
                "watchEndpointMusicConfig": { "musicVideoType": kind }
            }
        }
    });
    let row = |kind| json!({
        "flexColumns": [{
            "musicResponsiveListItemFlexColumnRenderer": {
                "text": { "runs": [{ "text": "Fixture", "navigationEndpoint": endpoint(kind) }] }
            }
        }]
    });
    let clip = parse_list_track(&row("MUSIC_VIDEO_TYPE_OMV")).unwrap();
    assert_eq!(clip.youtube_clip_url().as_deref(), Some("https://www.youtube.com/watch?v=clip-id_123"));
    let audio = parse_list_track(&row("MUSIC_VIDEO_TYPE_ATV")).unwrap();
    assert!(audio.youtube_clip_url().is_none());
    let invalid = Track { uri: "ytm:track:clip?id_123".into(), ..clip };
    assert!(invalid.youtube_clip_url().is_none());
}

// ---------------------------------------------------------------------------
// Public loaders

pub async fn load_home(client: &YtmClient, facet_params: &str) -> Result<HomeData, SpotifyError> {
    let mut body = json!({ "browseId": "FEmusic_home" });
    if !facet_params.is_empty() {
        body["params"] = json!(facet_params);
    }
    let v = client.call("browse", body).await?;
    let mut home = parse_home(&v);

    // Follow one continuation page when available.
    let sec = &v["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["sectionListRenderer"];
    if let Some(tok) = continuation(sec) {
        if let Ok(v2) = client.call("browse", json!({ "continuation": tok })).await {
            let cont = &v2["continuationContents"]["sectionListContinuation"]["contents"];
            home.sections.extend(parse_sections(cont));
        }
    }

    // Anonymous Home on fresh visitor IDs often has only 0-1 shelves; enrich with Explore & New Releases.
    if facet_params.is_empty() && home.sections.len() < 3 {
        let (explore, new_albums) = tokio::join!(
            client.call("browse", json!({ "browseId": "FEmusic_explore" })),
            client.call("browse", json!({ "browseId": "FEmusic_new_releases_albums" })),
        );
        if let Ok(ev) = explore {
            let esec = &ev["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]
                ["tabRenderer"]["content"]["sectionListRenderer"];
            for s in parse_sections(&esec["contents"]) {
                if !home.sections.iter().any(|h| h.title == s.title) {
                    home.sections.push(s);
                }
            }
        }
        if let Ok(nv) = new_albums {
            let nsec = &nv["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]
                ["tabRenderer"]["content"]["sectionListRenderer"];
            for s in parse_sections(&nsec["contents"]) {
                if !home.sections.iter().any(|h| h.title == s.title) {
                    home.sections.push(s);
                }
            }
            // Some new-releases responses use a single gridRenderer instead of a carousel.
            for item in arr(&nsec["contents"]) {
                let grid = &item["gridRenderer"];
                if !grid.is_null() {
                    let cards: Vec<Card> = arr(&grid["items"])
                        .iter()
                        .filter_map(|i| parse_two_row_card(&i["musicTwoRowItemRenderer"]))
                        .collect();
                    if !cards.is_empty() {
                        home.sections.insert(
                            0,
                            HomeSection {
                                title: "New releases".into(),
                                subtitle: "YouTube Music".into(),
                                cards,
                            },
                        );
                    }
                }
            }
        }
        // Keep music shelves (Trending, New releases, etc.) at the top ahead of podcasts.
        home.sections.sort_by_key(|s| {
            let t = s.title.to_lowercase();
            usize::from(t.contains("podcast") || t.contains("episode"))
        });
    }
    Ok(home)
}

pub async fn load_browse(client: &YtmClient) -> Result<Vec<BrowseCard>, SpotifyError> {
    let v = client
        .call("browse", json!({ "browseId": "FEmusic_moods_and_genres" }))
        .await?;
    Ok(parse_moods(&v))
}

pub async fn load_mood_cards(
    client: &YtmClient,
    params: &str,
) -> Result<(String, Vec<Card>), SpotifyError> {
    let v = client
        .call(
            "browse",
            json!({ "browseId": "FEmusic_moods_and_genres_category", "params": params }),
        )
        .await?;
    let title = text(&v["header"]["musicHeaderRenderer"]["title"])
        .unwrap_or_else(|| "YouTube Music".into());
    let sec = &v["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["sectionListRenderer"];
    let sections = parse_sections(&sec["contents"]);
    let cards = sections.into_iter().flat_map(|s| s.cards).collect();
    Ok((title, cards))
}

pub async fn load_search(client: &YtmClient, query: &str) -> Result<SearchData, SpotifyError> {
    let q = query.trim();
    if q.is_empty() {
        return Ok(SearchData::default());
    }
    let lead_fut = client.call("search", json!({ "query": q }));
    let songs_fut = client.call("search", json!({ "query": q, "params": FILTER_SONGS }));
    let albums_fut = client.call("search", json!({ "query": q, "params": FILTER_ALBUMS }));
    let artists_fut = client.call("search", json!({ "query": q, "params": FILTER_ARTISTS }));
    let playlists_fut = client.call("search", json!({ "query": q, "params": FILTER_PLAYLISTS }));
    let (lead, songs, albums, artists, playlists) =
        tokio::join!(lead_fut, songs_fut, albums_fut, artists_fut, playlists_fut);

    let mut out = SearchData {
        query: q.to_owned(),
        ..Default::default()
    };
    if let Ok(v) = &lead {
        parse_search_lead(v, &mut out);
    }
    if let Ok(v) = &songs {
        out.tracks = search_rows(v)
            .into_iter()
            .filter_map(|r| parse_list_track(&r["musicResponsiveListItemRenderer"]))
            .collect();
    }
    if let Ok(v) = &albums {
        let mut parsed: Vec<Card> = search_rows(v)
            .into_iter()
            .filter_map(|r| parse_list_card(&r["musicResponsiveListItemRenderer"]))
            .collect();
        dedup_extend_cards(&mut out.albums, &mut parsed);
    }
    if let Ok(v) = &artists {
        let mut parsed: Vec<Card> = search_rows(v)
            .into_iter()
            .filter_map(|r| parse_list_card(&r["musicResponsiveListItemRenderer"]))
            .collect();
        dedup_extend_cards(&mut out.artists, &mut parsed);
    }
    if let Ok(v) = &playlists {
        let mut parsed: Vec<Card> = search_rows(v)
            .into_iter()
            .filter_map(|r| parse_list_card(&r["musicResponsiveListItemRenderer"]))
            .collect();
        dedup_extend_cards(&mut out.playlists, &mut parsed);
    }
    if out.top.is_none() {
        if let Some(first) = out.tracks.first() {
            out.top = Some(TopResult::Track(first.clone()));
        } else if let Some(first) = out.artists.first().or_else(|| out.albums.first()) {
            out.top = Some(TopResult::Card(first.clone()));
        }
    }
    if lead.is_err() && songs.is_err() && albums.is_err() && artists.is_err() && playlists.is_err() {
        return Err(songs.unwrap_err());
    }
    Ok(out)
}

pub async fn load_album(client: &YtmClient, uri: &str) -> Result<AlbumPage, SpotifyError> {
    let id = ytm_id(uri).unwrap_or(uri);
    let v = client.call("browse", json!({ "browseId": id })).await?;
    parse_album(&v, id).ok_or_else(|| ytm_err("YouTube Music returned an empty album"))
}

pub async fn load_playlist(client: &YtmClient, uri: &str) -> Result<PlaylistPage, SpotifyError> {
    let raw_id = ytm_id(uri).unwrap_or(uri);
    let id = raw_id.strip_prefix("VL").unwrap_or(raw_id);
    let browse = if id.starts_with("MPSP") || id.starts_with("FE") {
        id.to_owned()
    } else {
        format!("VL{id}")
    };
    let v = client.call("browse", json!({ "browseId": browse })).await?;
    let (mut page, mut token) = parse_playlist(&v, id)
        .ok_or_else(|| ytm_err("YouTube Music returned an empty playlist"))?;
    let max_tracks = if id.starts_with("RD") { 100 } else { 5000 };
    let mut visited = std::collections::HashSet::new();
    let generation = client.session.generation();
    while page.tracks.len() < max_tracks {
        let Some(cont) = token.take() else {
            break;
        };
        if visited.len() >= 100 || !visited.insert(cont.clone()) || generation != client.session.generation() {
            break;
        }
        let Ok(next_v) = client
            .call("browse", json!({ "continuation": cont }))
            .await
        else {
            break;
        };
        let Some((more, next_token)) = parse_playlist_continuation(&next_v) else {
            break;
        };
        if more.is_empty() {
            break;
        }
        page.tracks.extend(more);
        token = next_token;
    }
    page.tracks.truncate(max_tracks);
    page.total_tracks = page.total_tracks.max(page.tracks.len() as u64);
    page.total_ms = page.tracks.iter().map(|t| t.duration_ms).sum();
    Ok(page)
}

pub async fn load_artist(client: &YtmClient, uri: &str) -> Result<ArtistPage, SpotifyError> {
    let id = ytm_id(uri).unwrap_or(uri);
    let v = client.call("browse", json!({ "browseId": id })).await?;
    parse_artist(&v, id).ok_or_else(|| ytm_err("YouTube Music returned an empty artist page"))
}

pub async fn load_track(client: &YtmClient, uri: &str) -> Result<Track, SpotifyError> {
    let id = ytm_id(uri).unwrap_or(uri);
    let v = client
        .call(
            "next",
            json!({
                "videoId": id,
                "isAudioOnly": true,
                "enablePersistentPlaylistPanel": true
            }),
        )
        .await?;
    let panel = &v["contents"]["singleColumnMusicWatchNextResultsRenderer"]["tabbedRenderer"]
        ["watchNextTabbedResultsRenderer"]["tabs"][0]["tabRenderer"]["content"]
        ["musicQueueRenderer"]["content"]["playlistPanelRenderer"];
    let (items, _) = parse_panel_tracks(panel);
    items
        .into_iter()
        .find(|t| ytm_id(&t.uri) == Some(id))
        .ok_or_else(|| ytm_err("Track not found on YouTube Music"))
}

pub async fn load_radio(
    client: &YtmClient,
    track_uri_str: &str,
    limit: usize,
) -> Result<Vec<Track>, SpotifyError> {
    let id = ytm_id(track_uri_str).unwrap_or(track_uri_str);
    let v = client
        .call(
            "next",
            json!({
                "playlistId": format!("RDAMVM{id}"),
                "params": "wAEB8gECeAE%3D",
                "enablePersistentPlaylistPanel": true,
                "isAudioOnly": true,
                "tunerSettingValue": "AUTOMIX_SETTING_NORMAL",
            }),
        )
        .await?;
    let panel = &v["contents"]["singleColumnMusicWatchNextResultsRenderer"]["tabbedRenderer"]
        ["watchNextTabbedResultsRenderer"]["tabs"][0]["tabRenderer"]["content"]
        ["musicQueueRenderer"]["content"]["playlistPanelRenderer"];
    let (mut tracks, _) = parse_panel_tracks(panel);
    tracks.retain(|t| ytm_id(&t.uri) != Some(id));
    tracks.truncate(limit);
    Ok(tracks)
}

// ---------------------------------------------------------------------------
// Home & Moods parsing

fn parse_home(v: &Value) -> HomeData {
    let sec = &v["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["sectionListRenderer"];
    let chips: Vec<HomeChip> = arr(&sec["header"]["chipCloudRenderer"]["chips"])
        .iter()
        .map(|c| &c["chipCloudChipRenderer"])
        .filter_map(|c| {
            let label = text(&c["text"])?;
            let selected = c["isSelected"].as_bool().unwrap_or(false);
            let ep = if selected {
                &c["onDeselectedCommand"]
            } else {
                &c["navigationEndpoint"]
            };
            let id = ep["browseEndpoint"]["params"]
                .as_str()
                .unwrap_or_default()
                .to_owned();
            if id.is_empty() && !selected {
                return None;
            }
            Some(HomeChip { id, label })
        })
        .collect();
    let sections = parse_sections(&sec["contents"]);
    HomeData {
        greeting: "YouTube Music".into(),
        chips,
        sections,
    }
}

fn parse_moods(v: &Value) -> Vec<BrowseCard> {
    let sec = &v["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]
        ["content"]["sectionListRenderer"];
    let mut out = Vec::new();
    for s in arr(&sec["contents"]) {
        let g = &s["gridRenderer"];
        for item in arr(&g["items"]) {
            let b = &item["musicNavigationButtonRenderer"];
            let Some(params) = b["clickCommand"]["browseEndpoint"]["params"].as_str() else {
                continue;
            };
            let Some(title) = text(&b["buttonText"]) else {
                continue;
            };
            let raw_color = b["solid"]["leftStripeColor"].as_u64().unwrap_or(0xFF333333) as u32;
            let rgb = raw_color & 0x00FF_FFFF;
            out.push(BrowseCard {
                uri: mood_uri(params),
                title,
                color: if rgb == 0 { 0x3b3b5c } else { rgb },
                art: ImageSet::default(),
            });
        }
    }
    out
}

fn parse_sections(contents: &Value) -> Vec<HomeSection> {
    let mut out = Vec::new();
    for s in arr(contents) {
        if let Some(sec) = parse_grid_section(&s["musicGridCarouselShelfViewModel"]) {
            out.push(sec);
            continue;
        }
        if let Some(sec) = parse_carousel_section(&s["musicCarouselShelfRenderer"]) {
            out.push(sec);
        }
    }
    out
}

fn parse_grid_section(g: &Value) -> Option<HomeSection> {
    if !g.is_object() {
        return None;
    }
    let title = g["header"]["sectionHeaderViewModel"]["headline"]["content"]
        .as_str()
        .filter(|t| !t.is_empty())
        .unwrap_or("Speed dial")
        .to_owned();
    let cards: Vec<Card> = arr(&g["contents"])
        .iter()
        .filter_map(|i| parse_lockup_card(&i["lockupViewModel"]))
        .collect();
    (!cards.is_empty()).then_some(HomeSection {
        title,
        subtitle: String::new(),
        cards,
    })
}

fn parse_carousel_section(r: &Value) -> Option<HomeSection> {
    if r.is_null() {
        return None;
    }
    let h = &r["header"]["musicCarouselShelfBasicHeaderRenderer"];
    let title = text(&h["title"])?;
    let subtitle = text(&h["strapline"]).unwrap_or_default();
    let items = arr(&r["contents"]);
    let mut cards = Vec::new();
    for item in items {
        if let Some(card) = parse_two_row_card(&item["musicTwoRowItemRenderer"]) {
            cards.push(card);
        } else if let Some(track) = parse_list_track(&item["musicResponsiveListItemRenderer"]) {
            cards.push(card_from_track(track));
        }
    }
    (!cards.is_empty()).then_some(HomeSection {
        title,
        subtitle,
        cards,
    })
}

// ---------------------------------------------------------------------------
// Search parsing

fn parse_search_lead(v: &Value, out: &mut SearchData) {
    let tabs = arr(&v["contents"]["tabbedSearchResultsRenderer"]["tabs"]);
    let tab = tabs
        .iter()
        .map(|t| &t["tabRenderer"])
        .find(|t| t["selected"] == true)
        .or_else(|| tabs.first().map(|t| &t["tabRenderer"]));
    let Some(tab) = tab else { return };
    for s in arr(&tab["content"]["sectionListRenderer"]["contents"]) {
        if out.top.is_none() {
            if let Some(top) = parse_top_result(&s["musicCardShelfRenderer"]) {
                out.top = Some(top);
            }
        }
        for i in arr(&s["itemSectionRenderer"]["contents"]) {
            let row = &i["musicResponsiveListItemRenderer"];
            if let Some(card) = parse_list_card(row) {
                match card.kind {
                    EntityKind::Artist => out.artists.push(card),
                    EntityKind::Album => out.albums.push(card),
                    EntityKind::Playlist => out.playlists.push(card),
                    _ => {}
                }
            }
        }
    }
}

fn parse_top_result(r: &Value) -> Option<TopResult> {
    if r.is_null() {
        return None;
    }
    let title = text(&r["title"])?;
    let nav = if r["title"]["runs"][0]["navigationEndpoint"].is_null() {
        &r["onTap"]
    } else {
        &r["title"]["runs"][0]["navigationEndpoint"]
    };
    let sub = &r["subtitle"];
    let art = parse_thumbs(&r["thumbnail"]["musicThumbnailRenderer"]);
    if let Some(video_id) = nav["watchEndpoint"]["videoId"].as_str() {
        let artists = parse_artist_refs(sub);
        let artist_names = join_artists(&artists);
        let duration_ms = runs(sub)
            .filter_map(|run| run["text"].as_str())
            .filter(|s| looks_like_duration(s))
            .find_map(parse_duration_ms)
            .unwrap_or(0);
        let track = Track {
            uri: track_uri(video_id),
            title,
            artists,
            artist_names,
            album: None,
            duration_ms,
            art,
            playable: true,
            explicit: has_explicit(&r["subtitleBadges"]),
            youtube_video: is_video(nav),
            ..Default::default()
        };
        return Some(TopResult::Track(track));
    }
    let (uri, kind) = parse_nav_target(nav)?;
    let round = kind == EntityKind::Artist;
    Some(TopResult::Card(Card {
        uri,
        kind,
        title,
        subtitle: text(sub).unwrap_or_default(),
        art,
        color: None,
        round,
        track: None,
    }))
}

fn search_rows(v: &Value) -> Vec<&Value> {
    let mut rows = Vec::new();
    let tabs = arr(&v["contents"]["tabbedSearchResultsRenderer"]["tabs"]);
    let tab = tabs
        .iter()
        .map(|t| &t["tabRenderer"])
        .find(|t| t["selected"] == true)
        .or_else(|| tabs.first().map(|t| &t["tabRenderer"]));
    if let Some(tab) = tab {
        for s in arr(&tab["content"]["sectionListRenderer"]["contents"]) {
            rows.extend(arr(&s["musicShelfRenderer"]["contents"]));
        }
    }
    rows
}

fn dedup_extend_cards(dst: &mut Vec<Card>, src: &mut Vec<Card>) {
    for c in src.drain(..) {
        if !dst.iter().any(|existing| existing.uri == c.uri) {
            dst.push(c);
        }
    }
}

// ---------------------------------------------------------------------------
// Album / Playlist / Artist parsers

fn parse_album(v: &Value, id: &str) -> Option<AlbumPage> {
    let two = &v["contents"]["twoColumnBrowseResultsRenderer"];
    let h = header_renderer(two)?;
    let title = text(&h["title"])?;
    let words: Vec<String> = runs(&h["subtitle"])
        .filter_map(|r| r["text"].as_str())
        .filter(|t| t.trim() != "•")
        .map(str::to_owned)
        .collect();
    let album_type = words.first().cloned().unwrap_or_else(|| "Album".into());
    let year = words
        .iter()
        .rev()
        .find(|w| w.len() == 4 && w.bytes().all(|b| b.is_ascii_digit()))
        .cloned()
        .unwrap_or_default();
    let artists = parse_header_links(&h["straplineTextOne"]);
    let artist_names = join_artists(&artists);
    let art = parse_thumbs(&h["thumbnail"]["musicThumbnailRenderer"]);
    let album_ref = AlbumRef {
        uri: album_uri(id),
        name: title.clone(),
    };
    let mut tracks = Vec::new();
    for s in arr(&two["secondaryContents"]["sectionListRenderer"]["contents"]) {
        for item in arr(&s["musicShelfRenderer"]["contents"]) {
            let Some(mut t) = parse_list_track(&item["musicResponsiveListItemRenderer"]) else {
                continue;
            };
            if t.art.sources.is_empty() {
                t.art = art.clone();
            }
            if t.artists.is_empty() {
                t.artists = artists.clone();
                t.artist_names = artist_names.clone();
            }
            if t.album.is_none() {
                t.album = Some(album_ref.clone());
            }
            if t.track_number == 0 {
                t.track_number = (tracks.len() + 1) as u32;
            }
            tracks.push(t);
        }
    }
    let total_ms = tracks.iter().map(|t| t.duration_ms).sum();
    Some(AlbumPage {
        uri: album_uri(id),
        title,
        artists,
        artist_names,
        art,
        color: None,
        tracks,
        total_ms,
        year,
        album_type,
        label: String::new(),
        copyright: String::new(),
    })
}

fn parse_playlist(v: &Value, id: &str) -> Option<(PlaylistPage, Option<String>)> {
    let two = &v["contents"]["twoColumnBrowseResultsRenderer"];
    let h = header_renderer(two)?;
    let title = text(&h["title"])?;
    let shelf = &two["secondaryContents"]["sectionListRenderer"]["contents"][0];
    let shelf = if shelf["musicPlaylistShelfRenderer"].is_null() {
        &shelf["musicShelfRenderer"]
    } else {
        &shelf["musicPlaylistShelfRenderer"]
    };
    let (tracks, token) = parse_playlist_rows(arr(&shelf["contents"]));
    let token = token.or_else(|| continuation(shelf));
    let owner = h["facepile"]["avatarStackViewModel"]["text"]["content"]
        .as_str()
        .map(str::to_owned)
        .or_else(|| parse_header_links(&h["straplineTextOne"]).first().map(|a| a.name.clone()))
        .unwrap_or_else(|| "YouTube Music".into());
    let thumb = &h["thumbnail"];
    let thumb = if thumb["musicThumbnailRenderer"].is_null() {
        &thumb["croppedSquareThumbnailRenderer"]
    } else {
        &thumb["musicThumbnailRenderer"]
    };
    let art = parse_thumbs(thumb);
    let total_tracks = tracks.len() as u64;
    let total_ms = tracks.iter().map(|t| t.duration_ms).sum();
    let description = text(&h["description"]["musicDescriptionShelfRenderer"]["description"])
        .unwrap_or_default();
    Some((
        PlaylistPage {
            uri: playlist_uri(id),
            title,
            description,
            owner,
            owner_id: String::new(),
            art,
            color: None,
            tracks,
            uids: Vec::new(),
            total_tracks,
            total_ms,
        },
        token,
    ))
}

fn parse_playlist_continuation(v: &Value) -> Option<(Vec<Track>, Option<String>)> {
    let items = &v["onResponseReceivedActions"][0]["appendContinuationItemsAction"]
        ["continuationItems"];
    if !items.is_null() {
        return Some(parse_playlist_rows(arr(items)));
    }
    let cont = &v["continuationContents"];
    let shelf = if cont["musicPlaylistShelfContinuation"].is_null() {
        &cont["musicShelfContinuation"]
    } else {
        &cont["musicPlaylistShelfContinuation"]
    };
    if shelf.is_null() {
        return None;
    }
    let (tracks, tok) = parse_playlist_rows(arr(&shelf["contents"]));
    Some((tracks, tok.or_else(|| continuation(shelf))))
}

fn parse_playlist_rows(items: &[Value]) -> (Vec<Track>, Option<String>) {
    let mut tracks = Vec::new();
    let mut token = None;
    for item in items {
        let endpoint=&item["continuationItemRenderer"]["continuationEndpoint"];
        if let Some(t)=std::iter::once(endpoint)
            .chain(arr(&endpoint["commandExecutorCommand"]["commands"]))
            .find_map(|c|c["continuationCommand"]["token"].as_str())
        {
            token = Some(t.to_owned());
            continue;
        }
        let r = &item["musicResponsiveListItemRenderer"];
        if r.is_null()
            || r["musicItemRendererDisplayPolicy"].as_str()
                == Some("MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT")
        {
            continue;
        }
        if let Some(t) = parse_list_track(r) {
            tracks.push(t);
        }
    }
    (tracks, token)
}

fn parse_artist(v: &Value, id: &str) -> Option<ArtistPage> {
    let h = ["musicImmersiveHeaderRenderer", "musicVisualHeaderRenderer"]
        .iter()
        .map(|k| &v["header"][*k])
        .find(|h| !h.is_null())?;
    let name = text(&h["title"])?;
    let art = parse_thumbs(&h["thumbnail"]["musicThumbnailRenderer"]);
    let sub = &h["subscriptionButton"]["subscribeButtonRenderer"];
    let followers = text(&sub["subscriberCountText"])
        .or_else(|| text(&sub["shortSubscriberCountText"]))
        .and_then(|s| parse_count(&s))
        .unwrap_or(0);
    let monthly_listeners = text(&h["monthlyListenerCount"])
        .and_then(|s| parse_count(&s))
        .unwrap_or(0);
    let mut bio = text(&h["description"]).unwrap_or_default();
    let sections = arr(
        &v["contents"]["singleColumnBrowseResultsRenderer"]["tabs"][0]["tabRenderer"]["content"]
            ["sectionListRenderer"]["contents"],
    );
    let mut top_tracks = Vec::new();
    let mut albums = Vec::new();
    let mut singles = Vec::new();
    for s in sections {
        let shelf = &s["musicShelfRenderer"];
        if !shelf.is_null() && top_tracks.is_empty() {
            top_tracks = arr(&shelf["contents"])
                .iter()
                .filter_map(|i| parse_list_track(&i["musicResponsiveListItemRenderer"]))
                .collect();
            continue;
        }
        if bio.is_empty() {
            if let Some(d) = text(&s["musicDescriptionShelfRenderer"]["description"]) {
                bio = d;
            }
        }
        let carousel = &s["musicCarouselShelfRenderer"];
        if carousel.is_null() {
            continue;
        }
        let title = text(&carousel["header"]["musicCarouselShelfBasicHeaderRenderer"]["title"])
            .unwrap_or_default();
        let is_single = title.to_lowercase().contains("single");
        for item in arr(&carousel["contents"]) {
            let Some(card) = parse_two_row_card(&item["musicTwoRowItemRenderer"]) else {
                continue;
            };
            if card.kind == EntityKind::Album {
                if is_single {
                    singles.push(card);
                } else {
                    albums.push(card);
                }
            }
        }
    }
    Some(ArtistPage {
        uri: artist_uri(id),
        name,
        bio,
        bio_html: String::new(),
        bio_type: String::new(),
        monthly_listeners,
        followers,
        art: art.clone(),
        header_art: art,
        color: None,
        top_tracks,
        albums,
        singles,
        verified: followers >= 100_000,
        ..Default::default()
    })
}

// ---------------------------------------------------------------------------
// Card & Track item parsers

fn card_from_track(t: Track) -> Card {
    Card {
        uri: t.uri.clone(),
        kind: EntityKind::Track,
        title: t.title.clone(),
        subtitle: t.artist_names.clone(),
        art: t.art.clone(),
        color: t.color,
        round: false,
        track: Some(t),
    }
}

fn parse_lockup_card(r: &Value) -> Option<Card> {
    if r.is_null() {
        return None;
    }
    let title = r["metadata"]["lockupMetadataViewModel"]["title"]["content"]
        .as_str()
        .filter(|t| !t.is_empty())?;
    let tap = &r["rendererContext"]["commandContext"]["onTap"]["innertubeCommand"];
    if tap.is_null() {
        return None;
    }
    let parts: Vec<&Value> = arr(
        &r["metadata"]["lockupMetadataViewModel"]["metadata"]["contentMetadataViewModel"]
            ["metadataRows"],
    )
    .iter()
    .flat_map(|row| arr(&row["metadataParts"]))
    .collect();
    let subtitle = parts
        .iter()
        .filter_map(|p| p["text"]["content"].as_str())
        .filter(|t| !t.is_empty())
        .collect::<Vec<_>>()
        .join(" • ");
    let art = parse_lockup_thumbs(r);
    if let Some(video_id) = tap["watchEndpoint"]["videoId"]
        .as_str()
        .filter(|s| !s.is_empty())
    {
        let track = Track {
            uri: track_uri(video_id),
            title: title.to_owned(),
            artists: Vec::new(),
            artist_names: subtitle.clone(),
            album: None,
            duration_ms: 0,
            art: art.clone(),
            playable: true,
            youtube_video: is_video(tap),
            ..Default::default()
        };
        return Some(Card {
            uri: track.uri.clone(),
            kind: EntityKind::Track,
            title: title.to_owned(),
            subtitle,
            art,
            color: None,
            round: false,
            track: Some(track),
        });
    }
    if let Some(pl) = tap["watchPlaylistEndpoint"]["playlistId"]
        .as_str()
        .filter(|s| !s.is_empty())
    {
        return Some(Card {
            uri: playlist_uri(pl),
            kind: EntityKind::Playlist,
            title: title.to_owned(),
            subtitle,
            art,
            color: None,
            round: false,
            track: None,
        });
    }
    let (uri, kind) = parse_nav_target(tap)?;
    Some(Card {
        uri,
        kind,
        title: title.to_owned(),
        subtitle,
        art,
        color: None,
        round: kind == EntityKind::Artist,
        track: None,
    })
}

fn parse_two_row_card(r: &Value) -> Option<Card> {
    if r.is_null() {
        return None;
    }
    let title = text(&r["title"])?;
    let subtitle = text(&r["subtitle"]).unwrap_or_default();
    let art = parse_thumbs(&r["thumbnailRenderer"]["musicThumbnailRenderer"]);
    let nav = &r["navigationEndpoint"];
    if let Some(video_id) = nav["watchEndpoint"]["videoId"].as_str() {
        let artists = parse_artist_refs(&r["subtitle"]);
        let artist_names = if artists.is_empty() {
            subtitle.clone()
        } else {
            join_artists(&artists)
        };
        let track = Track {
            uri: track_uri(video_id),
            title: title.clone(),
            artists,
            artist_names,
            album: None,
            duration_ms: 0,
            art: art.clone(),
            playable: true,
            explicit: has_explicit(&r["subtitleBadges"]),
            youtube_video: is_video(nav),
            ..Default::default()
        };
        return Some(Card {
            uri: track.uri.clone(),
            kind: EntityKind::Track,
            title,
            subtitle,
            art,
            color: None,
            round: false,
            track: Some(track),
        });
    }
    if let Some(pl) = nav["watchPlaylistEndpoint"]["playlistId"].as_str() {
        return Some(Card {
            uri: playlist_uri(pl),
            kind: EntityKind::Playlist,
            title,
            subtitle,
            art,
            color: None,
            round: false,
            track: None,
        });
    }
    let (uri, kind) = parse_nav_target(nav)?;
    Some(Card {
        uri,
        kind,
        title,
        subtitle,
        art,
        color: None,
        round: kind == EntityKind::Artist,
        track: None,
    })
}

fn parse_list_card(r: &Value) -> Option<Card> {
    if r.is_null() {
        return None;
    }
    let (uri, kind) = parse_nav_target(&r["navigationEndpoint"])?;
    let cols = arr(&r["flexColumns"]);
    let col = |i: usize| {
        cols.get(i)
            .map(|c| &c["musicResponsiveListItemFlexColumnRenderer"]["text"])
    };
    let title = text(col(0)?)?;
    let subtitle = col(1).and_then(text).unwrap_or_default();
    let art = parse_thumbs(&r["thumbnail"]["musicThumbnailRenderer"]);
    Some(Card {
        uri,
        kind,
        title,
        subtitle,
        art,
        color: None,
        round: kind == EntityKind::Artist,
        track: None,
    })
}

fn parse_list_track(r: &Value) -> Option<Track> {
    if r.is_null() {
        return None;
    }
    let cols = arr(&r["flexColumns"]);
    let col = |i: usize| {
        cols.get(i)
            .map(|c| &c["musicResponsiveListItemFlexColumnRenderer"]["text"])
    };
    let title = text(col(0)?)?;
    let overlay = &r["overlay"]["musicItemThumbnailOverlayRenderer"]["content"]
        ["musicPlayButtonRenderer"]["playNavigationEndpoint"];
    let video_id = r["playlistItemData"]["videoId"]
        .as_str()
        .or_else(|| {
            runs(col(0)?).find_map(|run| run["navigationEndpoint"]["watchEndpoint"]["videoId"].as_str())
        })
        .or_else(|| {
            overlay["watchEndpoint"]["videoId"].as_str()
        })?;
    let mut artists = Vec::new();
    let mut album = None;
    let mut duration_ms = 0u64;
    let mut playcount = None;
    let mut in_artists = true;
    for c in 1..cols.len() {
        let Some(col_val) = col(c) else { continue };
        let column = arr(&col_val["runs"]);
        for (i, run) in column.iter().enumerate() {
            let name = run["text"].as_str().unwrap_or_default();
            let pt = page_type(run);
            let bid = browse_id(run);
            if c == 1 && in_artists {
                match name.trim() {
                    "•" => in_artists = false,
                    "," | "&" | "" => {}
                    "Song" | "Video" | "Música" | "Vídeo" if i == 0 => {}
                    n if pt.is_none_or(|k| {
                        matches!(k, "MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL")
                    }) && !looks_like_duration(n)
                        && !n.ends_with("plays") =>
                    {
                        artists.push(ArtistRef {
                            uri: bid.as_deref().map(artist_uri).unwrap_or_default(),
                            name: n.to_owned(),
                        });
                    }
                    _ => {}
                }
                if in_artists {
                    continue;
                }
            }
            match pt {
                Some("MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL") => {
                    let uri = bid.map(|b| artist_uri(&b)).unwrap_or_default();
                    if let Some(existing) = artists
                        .iter_mut()
                        .find(|a| a.name == name && a.uri.is_empty())
                    {
                        existing.uri = uri;
                    } else if !artists.iter().any(|a| a.name == name) {
                        artists.push(ArtistRef {
                            uri,
                            name: name.to_owned(),
                        });
                    }
                }
                Some("MUSIC_PAGE_TYPE_ALBUM") => {
                    if let Some(b) = bid {
                        album = Some(AlbumRef {
                            uri: album_uri(&b),
                            name: name.to_owned(),
                        });
                    }
                }
                _ if duration_ms == 0 && looks_like_duration(name) => {
                    duration_ms = parse_duration_ms(name).unwrap_or(0);
                }
                _ if playcount.is_none() && name.ends_with("plays") => {
                    playcount = parse_count(name);
                }
                _ => {}
            }
        }
        in_artists = false;
    }
    if let Some(d) = r["fixedColumns"][0]["musicResponsiveListItemFixedColumnRenderer"]["text"]
        ["runs"][0]["text"]
        .as_str()
        .and_then(parse_duration_ms)
    {
        duration_ms = d;
    }
    let track_number = text(&r["index"]).and_then(|n| n.parse().ok()).unwrap_or(0);
    let artist_names = join_artists(&artists);
    Some(Track {
        uri: track_uri(video_id),
        title,
        artists,
        artist_names,
        album,
        duration_ms,
        art: parse_thumbs(&r["thumbnail"]["musicThumbnailRenderer"]),
        color: None,
        playable: true,
        explicit: has_explicit(&r["badges"]),
        youtube_video: std::iter::once(overlay)
            .chain(std::iter::once(&r["navigationEndpoint"]))
            .chain(runs(col(0)?).map(|run| &run["navigationEndpoint"]))
            .any(is_video),
        track_number,
        disc_number: 1,
        playcount,
        added_at: String::new(),
        narration: None,
    })
}

fn parse_panel_tracks(panel: &Value) -> (Vec<Track>, Option<String>) {
    let mut tracks = Vec::new();
    for item in arr(&panel["contents"]) {
        let wrapped =
            &item["playlistPanelVideoWrapperRenderer"]["primaryRenderer"]["playlistPanelVideoRenderer"];
        let r = if wrapped.is_null() {
            &item["playlistPanelVideoRenderer"]
        } else {
            wrapped
        };
        if let Some(t) = parse_panel_item(r) {
            tracks.push(t);
        }
    }
    (tracks, continuation(panel))
}

fn parse_panel_item(r: &Value) -> Option<Track> {
    let id = r["videoId"].as_str()?;
    let title = text(&r["title"])?;
    let byline = &r["longBylineText"];
    let mut artists = parse_artist_refs(byline);
    if artists.is_empty() {
        if let Some(name) = runs(byline).next().and_then(|r| r["text"].as_str()) {
            artists.push(ArtistRef {
                uri: String::new(),
                name: name.to_owned(),
            });
        }
    }
    let album = runs(byline)
        .find(|run| page_type(run) == Some("MUSIC_PAGE_TYPE_ALBUM"))
        .and_then(|run| {
            Some(AlbumRef {
                uri: album_uri(&browse_id(run)?),
                name: run["text"].as_str()?.to_owned(),
            })
        });
    let duration_ms = text(&r["lengthText"])
        .as_deref()
        .and_then(parse_duration_ms)
        .unwrap_or(0);
    let artist_names = join_artists(&artists);
    Some(Track {
        uri: track_uri(id),
        title,
        artists,
        artist_names,
        album,
        duration_ms,
        art: parse_thumbs(r),
        color: None,
        playable: true,
        explicit: has_explicit(&r["badges"]),
        youtube_video: is_video(&r["navigationEndpoint"]),
        track_number: 0,
        disc_number: 1,
        playcount: None,
        added_at: String::new(),
        narration: None,
    })
}

// ---------------------------------------------------------------------------
// Low-level JSON helpers

fn arr(v: &Value) -> &[Value] {
    v.as_array().map(Vec::as_slice).unwrap_or_default()
}

fn runs(v: &Value) -> impl Iterator<Item = &Value> {
    arr(&v["runs"]).iter()
}

fn text(v: &Value) -> Option<String> {
    let s: String = runs(v).filter_map(|r| r["text"].as_str()).collect();
    (!s.is_empty()).then_some(s)
}

fn header_renderer(two: &Value) -> Option<&Value> {
    let c = &two["tabs"][0]["tabRenderer"]["content"]["sectionListRenderer"]["contents"][0];
    [
        &c["musicResponsiveHeaderRenderer"],
        &c["musicEditablePlaylistDetailHeaderRenderer"]["header"]["musicResponsiveHeaderRenderer"],
    ]
    .into_iter()
    .find(|h| !h.is_null())
}

fn continuation(sec: &Value) -> Option<String> {
    sec["continuations"][0]["nextContinuationData"]["continuation"]
        .as_str()
        .map(str::to_owned)
}

fn page_type(v: &Value) -> Option<&str> {
    let nav = if v["navigationEndpoint"].is_null() {
        v
    } else {
        &v["navigationEndpoint"]
    };
    nav["browseEndpoint"]["browseEndpointContextSupportedConfigs"]
        ["browseEndpointContextMusicConfig"]["pageType"]
        .as_str()
}

fn browse_id(v: &Value) -> Option<String> {
    let nav = if v["navigationEndpoint"].is_null() {
        v
    } else {
        &v["navigationEndpoint"]
    };
    nav["browseEndpoint"]["browseId"].as_str().map(str::to_owned)
}

fn parse_nav_target(nav: &Value) -> Option<(String, EntityKind)> {
    let id = nav["browseEndpoint"]["browseId"].as_str()?;
    match page_type(nav)? {
        "MUSIC_PAGE_TYPE_ALBUM" | "MUSIC_PAGE_TYPE_AUDIOBOOK" => {
            Some((album_uri(id), EntityKind::Album))
        }
        "MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL" => {
            Some((artist_uri(id), EntityKind::Artist))
        }
        "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" => Some((
            artist_uri(id.strip_prefix("MPLA").unwrap_or(id)),
            EntityKind::Artist,
        )),
        "MUSIC_PAGE_TYPE_PLAYLIST" | "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" => {
            Some((playlist_uri(id), EntityKind::Playlist))
        }
        _ => None,
    }
}

fn parse_artist_refs(v: &Value) -> Vec<ArtistRef> {
    runs(v)
        .filter(|run| {
            matches!(
                page_type(run),
                Some("MUSIC_PAGE_TYPE_ARTIST" | "MUSIC_PAGE_TYPE_USER_CHANNEL")
            )
        })
        .filter_map(|run| {
            let name = run["text"].as_str()?.trim();
            (!name.is_empty()).then(|| ArtistRef {
                uri: browse_id(run).map(|b| artist_uri(&b)).unwrap_or_default(),
                name: name.to_owned(),
            })
        })
        .collect()
}

fn parse_header_links(v: &Value) -> Vec<ArtistRef> {
    let mut out = parse_artist_refs(v);
    if out.is_empty() {
        for run in runs(v) {
            let name = run["text"].as_str().unwrap_or_default().trim();
            if !name.is_empty() && name != "•" && name != "," && name != "&" {
                out.push(ArtistRef {
                    uri: browse_id(run).map(|b| artist_uri(&b)).unwrap_or_default(),
                    name: name.to_owned(),
                });
            }
        }
    }
    out
}

fn join_artists(artists: &[ArtistRef]) -> String {
    artists
        .iter()
        .map(|a| a.name.as_str())
        .collect::<Vec<_>>()
        .join(", ")
}

fn parse_thumbs(r: &Value) -> ImageSet {
    let sources = arr(&r["thumbnail"]["thumbnails"])
        .iter()
        .filter_map(|t| {
            let url = t["url"].as_str()?.to_owned();
            Some(ImageSource {
                url,
                width: t["width"].as_u64().map(|n| n as u32),
                height: t["height"].as_u64().map(|n| n as u32),
            })
        })
        .collect();
    ImageSet { sources }
}

fn parse_lockup_thumbs(r: &Value) -> ImageSet {
    let image = &r["contentImage"];
    let sources = image["thumbnailViewModel"]["image"]["sources"]
        .as_array()
        .or_else(|| {
            image["collectionThumbnailViewModel"]["primaryThumbnail"]["thumbnailViewModel"]
                ["image"]["sources"]
                .as_array()
        })
        .map(Vec::as_slice)
        .unwrap_or_default()
        .iter()
        .filter_map(|t| {
            Some(ImageSource {
                url: t["url"].as_str()?.to_owned(),
                width: t["width"].as_u64().map(|n| n as u32),
                height: t["height"].as_u64().map(|n| n as u32),
            })
        })
        .collect();
    ImageSet { sources }
}

fn has_explicit(badges: &Value) -> bool {
    arr(badges).iter().any(|b| {
        b["musicInlineBadgeRenderer"]["icon"]["iconType"] == "MUSIC_EXPLICIT_BADGE"
    })
}

fn looks_like_duration(s: &str) -> bool {
    s.contains(':')
        && s.split(':')
            .all(|p| !p.is_empty() && p.bytes().all(|b| b.is_ascii_digit()))
}

fn parse_duration_ms(s: &str) -> Option<u64> {
    let secs = s
        .split(':')
        .try_fold(0u64, |acc, p| Some(acc * 60 + p.trim().parse::<u64>().ok()?))?;
    Some(secs * 1000)
}

fn parse_count(s: &str) -> Option<u64> {
    let start = s.find(|c: char| c.is_ascii_digit())?;
    let rest = &s[start..];
    let mut num = String::new();
    let mut end = 0;
    for (idx, c) in rest.char_indices() {
        if c.is_ascii_digit() || c == '.' || c == ',' {
            num.push(if c == ',' { '.' } else { c });
            end = idx + c.len_utf8();
        } else {
            break;
        }
    }
    let tail = rest[end..].trim_start();
    let mult = match tail.chars().next() {
        Some('K' | 'k') => 1e3,
        Some('M' | 'm') => 1e6,
        Some('B' | 'b') => 1e9,
        _ => 1.0,
    };
    let normalized = if mult == 1.0 {
        num.replace('.', "")
    } else {
        num
    };
    Some((normalized.parse::<f64>().ok()? * mult).round() as u64)
}

/// The same authenticated library browse used by the web client; public catalog stays available to guests.
pub async fn load_account_library(
    client: &YtmClient,
) -> Result<crate::catalog::LibraryV3, SpotifyError> {
    if !client.session.connected() {
        return Ok(Default::default());
    }
    let generation = client.session.generation();
    // Music's recent-activity ordering. Fall back to the canonical browse page if the preset expires.
    const RECENT: &str = "4qmFsgIrEhdGRW11c2ljX2xpa2VkX3BsYXlsaXN0cxoQZ2dNR0tnUUlBQkFCb0FZQg%3D%3D";
    let mut response = match client.call("browse", json!({"continuation":RECENT})).await {
        Ok(v)
            if v.pointer("/continuationContents/sectionListContinuation/contents")
                .is_some() =>
        {
            v
        }
        _ => {
            client
                .call("browse", json!({"browseId":"FEmusic_liked_playlists"}))
                .await?
        }
    };
    let mut items = Vec::new();
    let mut seen = std::collections::HashSet::new();
    for page in 0..100 {
        if client.session.generation() != generation
            || response
                .pointer("/responseContext/mainAppWebResponseContext/loggedOut")
                .and_then(Value::as_bool)
                == Some(true)
        {
            return Err(ytm_err("YouTube session expired. Reconnect your account."));
        }
        let mut budget = 25000;
        collect_library(&response, 0, &mut budget, &mut items, &mut seen);
        if page == 99 || items.len() >= 2000 {
            break;
        }
        let Some(token) = library_next(&response) else {
            break;
        };
        if !seen.insert(format!("continuation:{token}")) {
            break;
        }
        match client.call("browse", json!({"continuation":token})).await {
            Ok(next) => response = next,
            Err(_) if !items.is_empty() => break,
            Err(e) => return Err(e),
        }
    }
    Ok(crate::catalog::LibraryV3 {
        total_count: items.len() as u64,
        items,
    })
}

fn library_next(response: &Value) -> Option<String> {
    let grid = find_field(response, "gridRenderer", 0)
        .or_else(|| response.pointer("/continuationContents/gridContinuation"));
    if let Some(token) = grid.and_then(continuation) {
        return Some(token);
    }
    let items = grid
        .map(|g| &g["items"])
        .or_else(|| find_field(response, "continuationItems", 0));
    if let Some(items) = items {
        for row in arr(items) {
            let endpoint = &row["continuationItemRenderer"]["continuationEndpoint"];
            let commands = arr(&endpoint["commandExecutorCommand"]["commands"]);
            if let Some(token) = std::iter::once(endpoint)
                .chain(commands)
                .find_map(|command| command["continuationCommand"]["token"].as_str())
            {
                return Some(token.to_owned());
            }
        }
    }
    find_field(response, "nextContinuationData", 0)?["continuation"]
        .as_str()
        .map(str::to_owned)
}
fn find_field<'a>(v: &'a Value, key: &str, depth: usize) -> Option<&'a Value> {
    if depth > 32 {
        return None;
    }
    match v {
        Value::Object(fields) => fields
            .get(key)
            .or_else(|| fields.values().find_map(|v| find_field(v, key, depth + 1))),
        Value::Array(values) => values.iter().find_map(|v| find_field(v, key, depth + 1)),
        _ => None,
    }
}
fn collect_library(
    v: &Value,
    depth: usize,
    budget: &mut usize,
    items: &mut Vec<crate::catalog::LibraryItem>,
    seen: &mut std::collections::HashSet<String>,
) {
    if depth > 32 || *budget == 0 || items.len() >= 2000 {
        return;
    }
    *budget -= 1;
    if let Some(fields) = v.as_object() {
        let card = fields
            .get("musicTwoRowItemRenderer")
            .and_then(parse_two_row_card)
            .or_else(|| {
                fields
                    .get("musicResponsiveListItemRenderer")
                    .and_then(parse_list_card)
            })
            .or_else(|| fields.get("lockupViewModel").and_then(parse_lockup_card));
        if let Some(card) =
            card.filter(|c| c.kind == EntityKind::Playlist && seen.insert(c.uri.clone()))
        {
            items.push(crate::catalog::LibraryItem {
                uri: card.uri,
                kind: crate::catalog::LibraryKind::Playlist,
                name: card.title,
                subtitle: card.subtitle,
                art: card.art,
                ..Default::default()
            });
        }
        for child in fields.values() {
            collect_library(child, depth + 1, budget, items, seen);
        }
    } else if let Some(values) = v.as_array() {
        for child in values {
            collect_library(child, depth + 1, budget, items, seen);
        }
    }
}
/// A selectable identity owned or managed by the signed-in Google account.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct AccountChannel {
    pub page_id: Option<String>,
    pub name: String,
    pub handle: Option<String>,
}

pub async fn load_account_channels(
    client: &YtmClient,
) -> Result<Vec<AccountChannel>, SpotifyError> {
    let account = client
        .session
        .account_for_channel(None)
        .ok_or_else(|| ytm_err("YouTube session expired. Reconnect your account."))?;
    let mut primary = client.clone();
    primary.session = super::session::WebSession::temporary(account);
    let response = primary.call("account/accounts_list", json!({})).await?;
    let channels = parse_account_channels(&response);
    if channels.is_empty() {
        return Err(ytm_err("YouTube did not return the channel list."));
    }
    Ok(channels)
}

pub async fn verify_account_channel(
    client: &YtmClient,
    account: &super::session::WebAccount,
) -> Result<(), SpotifyError> {
    let mut candidate = client.clone();
    candidate.session = super::session::WebSession::temporary(account.clone());
    load_account_profile(&candidate).await.map(|_| ())
}

fn parse_account_channels(response: &Value) -> Vec<AccountChannel> {
    fn collect<'a>(node: &'a Value, depth: usize, out: &mut Vec<&'a Value>) {
        if depth > 40 {
            return;
        }
        match node {
            Value::Object(fields) => {
                if let Some(item) = fields.get("accountItem") {
                    out.push(item);
                } else {
                    for child in fields.values() {
                        collect(child, depth + 1, out);
                    }
                }
            }
            Value::Array(children) => {
                for child in children {
                    collect(child, depth + 1, out);
                }
            }
            _ => {}
        }
    }
    let plain = |value: &Value| {
        value
            .get("simpleText")
            .and_then(Value::as_str)
            .map(str::to_owned)
            .or_else(|| text(value))
            .map(|text| text.trim().to_owned())
            .filter(|text| !text.is_empty())
    };
    let mut items = Vec::new();
    collect(response, 0, &mut items);
    let entries: Vec<_> = items
        .into_iter()
        .filter_map(|item| {
            let tokens =
                arr(&item["serviceEndpoint"]["selectActiveIdentityEndpoint"]["supportedTokens"]);
            let page_id = tokens
                .iter()
                .find_map(|t| t["pageIdToken"]["pageId"].as_str())
                .map(str::to_owned);
            if page_id.as_ref().is_some_and(|id| {
                id.is_empty() || id.len() > 32 || !id.bytes().all(|c| c.is_ascii_digit())
            }) {
                return None;
            }
            let owner = tokens
                .iter()
                .find_map(|t| t["datasyncIdToken"]["datasyncIdToken"].as_str())
                .and_then(|token| token.split_once("||"))
                .map(|(page, manager)| if manager.is_empty() { page } else { manager })
                .filter(|id| !id.is_empty());
            let name = plain(&item["accountName"])?;
            let handle = plain(&item["channelHandle"])
                .or_else(|| plain(&item["accountByline"]).filter(|name| name.starts_with('@')));
            Some((
                item["isSelected"].as_bool() == Some(true),
                owner,
                AccountChannel {
                    page_id,
                    name,
                    handle,
                },
            ))
        })
        .collect();
    let Some((_, owner, primary)) = entries
        .iter()
        .find(|(selected, _, channel)| *selected && channel.page_id.is_none())
    else {
        return Vec::new();
    };
    let only_account = entries
        .iter()
        .filter(|(_, _, channel)| channel.page_id.is_none())
        .count()
        == 1;
    let mut result = vec![primary.clone()];
    let mut ids = std::collections::HashSet::new();
    for (_, manager, channel) in &entries {
        let owned = match (owner, manager) {
            (Some(owner), Some(manager)) => owner == manager,
            _ => only_account,
        };
        if let Some(page) = channel.page_id.as_ref().filter(|_| owned) {
            if ids.insert(page) {
                result.push(channel.clone());
            }
        }
    }
    result
}

#[test]
fn channel_picker_lists_every_owned_channel_and_excludes_other_accounts() {
    let item = |name: String, id: Option<String>, manager: &str, selected: bool| {
        let token = id
            .as_deref()
            .map_or_else(|| format!("{manager}||"), |id| format!("{id}||{manager}"));
        let mut tokens = vec![json!({"datasyncIdToken":{"datasyncIdToken":token}})];
        if let Some(id) = id {
            tokens.push(json!({"pageIdToken":{"pageId":id}}));
        }
        json!({"accountItem":{"accountName":{"simpleText":name},"isSelected":selected,
            "serviceEndpoint":{"selectActiveIdentityEndpoint":{"supportedTokens":tokens}}}})
    };
    let mut items = vec![
        item("Principal".into(), None, "10", true),
        item("Outra conta".into(), None, "20", false),
    ];
    for id in 100..112 {
        items.push(item(id.to_string(), Some(id.to_string()), "10", false));
    }
    items.push(item("Canal alheio".into(), Some("500".into()), "20", false));
    items.push(item("Duplicado".into(), Some("100".into()), "10", false));
    let channels = parse_account_channels(&json!({"items":items}));
    assert_eq!(channels.len(), 13);
    assert_eq!(channels[0].name, "Principal");
    assert_eq!(channels.last().unwrap().page_id.as_deref(), Some("111"));
}

pub async fn load_account_profile(
    client: &YtmClient,
) -> Result<crate::actions::UserProfile, SpotifyError> {
    if !client.session.connected() {
        return Ok(crate::actions::UserProfile {
            display_name: "YouTube Music".into(),
            ..Default::default()
        });
    }
    let response = client.call("account/account_menu", json!({})).await?;
    let header = find_field(&response, "activeAccountHeaderRenderer", 0)
        .ok_or_else(|| ytm_err("YouTube session expired. Reconnect your account."))?;
    let display_name = header["accountName"]["simpleText"].as_str().map(str::to_owned)
        .or_else(|| text(&header["accountName"]))
        .unwrap_or_else(|| "YouTube Music".into());
    let sources = header["accountPhoto"]["thumbnails"]
        .as_array()
        .into_iter()
        .flatten()
        .filter_map(|image| {
            let url = image["url"].as_str()?;
            let parsed = reqwest::Url::parse(url).ok()?;
            (parsed.scheme() == "https"
                && matches!(
                    parsed.host_str(),
                    Some(
                        "yt3.ggpht.com" | "yt3.googleusercontent.com" | "lh3.googleusercontent.com"
                    )
                ))
            .then(|| ImageSource {
                url: url.into(),
                width: image["width"].as_u64().map(|v| v.min(4096) as u32),
                height: image["height"].as_u64().map(|v| v.min(4096) as u32),
            })
        })
        .collect();
    Ok(crate::actions::UserProfile {
        username: format!("youtube-session-{}", client.session.generation()),
        display_name,
        avatar: ImageSet { sources },
        ..Default::default()
    })
}

#[cfg(test)]
mod account_library_tests {
    use super::*;
    #[test]
    fn private_playlists_are_deduplicated_and_unrelated_cards_ignored() {
        let playlist = json!({"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Synthetic private list"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"VLsynthetic_list","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_PLAYLIST"}}}}}});
        let response = json!({"contents":[playlist.clone(),playlist,{"unrelated":"value"}]});
        let mut out = vec![];
        let mut seen = std::collections::HashSet::new();
        let mut budget = 1000;
        collect_library(&response, 0, &mut budget, &mut out, &mut seen);
        assert_eq!(out.len(), 1);
        assert_eq!(out[0].name, "Synthetic private list");
        assert_eq!(out[0].uri, "ytm:playlist:synthetic_list");
    }
    #[test]
    fn grid_and_appended_pages_follow_only_continuation_commands() {
        let grid = json!({"continuationContents":{"gridContinuation":{"continuations":[{"nextContinuationData":{"continuation":"grid"}}]}}});
        assert_eq!(library_next(&grid).as_deref(), Some("grid"));
        let end = json!({"continuationItemRenderer":{"continuationEndpoint":{"commandExecutorCommand":{"commands":[{"popup":{}},{"continuationCommand":{"token":"next"}}]}}}});
        let append = json!({"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[end]}}]});
        assert_eq!(library_next(&append).as_deref(), Some("next"));
        assert_eq!(
            library_next(&json!({"menu":{"continuationCommand":{"token":"wrong"}}})),
            None
        );
    }
    #[test]
    fn recursive_library_has_a_visit_budget() {
        let response = json!({"children":[{}, {}, {}]});
        let mut out = vec![];
        let mut seen = std::collections::HashSet::new();
        let mut budget = 1;
        collect_library(&response, 0, &mut budget, &mut out, &mut seen);
        assert_eq!(budget, 0);
        assert!(out.is_empty());
    }
}
