use reqwest::Url;

pub fn video_id(url: &Url) -> Option<String> {
    if url.scheme() != "https"
        || url.port().is_some()
        || !url.username().is_empty()
        || url.password().is_some()
    {
        return None;
    }
    let id = match (url.host_str()?, url.path()) {
        ("youtu.be", path) => path.strip_prefix('/')?.to_owned(),
        ("youtube.com" | "www.youtube.com" | "m.youtube.com", "/watch") => url
            .query_pairs()
            .find(|(key, _)| key == "v")?
            .1
            .into_owned(),
        ("youtube.com" | "www.youtube.com" | "m.youtube.com", path) => {
            path.strip_prefix("/shorts/")?.to_owned()
        }
        _ => return None,
    };
    (id.len() == 11
        && id
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b"-_".contains(&b)))
    .then_some(id)
}

#[cfg(windows)]
pub mod embed {
    use super::{allowed_navigation, destination};
    use rust_glass::{winit::window::Window, Id, Rect};
    use wry::{dpi, NewWindowResponse, WebView, WebViewBuilder};

    pub const SLOT: &str = "youtube-video-slot";

    #[derive(Default)]
    pub struct Player {
        view: Option<WebView>,
        current: Option<String>,
        context: Option<wry::WebContext>,
        bounds: Rect,
        scale: f32,
        checked: f64,
        sampled: f64,
        metadata: Option<(
            std::sync::mpsc::Sender<(String, String)>,
            std::sync::mpsc::Receiver<(String, String)>,
        )>,
    }

    impl Player {
        pub fn update(&mut self, window: &Window, slot: Option<(String, Rect)>, scale: f32) {
            let Some((id, rect)) = slot else {
                if let Some(view) = &self.view {
                    let _ = view.set_visible(false);
                }
                return;
            };
            let bounds = wry::Rect {
                position: dpi::PhysicalPosition::new(
                    (rect.left() * scale).round() as i32,
                    (rect.top() * scale).round() as i32,
                )
                .into(),
                size: dpi::PhysicalSize::new(
                    (rect.width() * scale).round() as u32,
                    (rect.height() * scale).round() as u32,
                )
                .into(),
            };
            if let Some(view) = &self.view {
                let _ = view.set_visible(true);
                let _ = view.set_bounds(bounds);
                if self.current.as_deref() != Some(&id) {
                    if let Some(target) = destination(&id) {
                        if view.load_url(&target).is_ok() {
                            self.current = Some(id);
                        }
                    }
                }
                self.bounds = rect;
                self.scale = scale;
                return;
            }
            if self.current.as_deref() != Some(&id) {
                let target = destination(&id).unwrap_or_else(|| "https://www.youtube.com/".into());
                let context = self.context.get_or_insert_with(|| {
                    wry::WebContext::new(Some(
                        rustify_core::user_data::data_dir().join("youtube-webview"),
                    ))
                });
                self.view = WebViewBuilder::new_with_web_context(context)
                    .with_url(&target)
                    .with_navigation_handler(|url| allowed_navigation(&url))
                    .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                    .with_bounds(bounds)
                    .build_as_child(window)
                    .inspect_err(|error| eprintln!("Lume YouTube player: {error}"))
                    .ok();
                if self.view.is_some() {
                    self.current = Some(id);
                }
            } else if self.bounds != rect || self.scale != scale {
                if let Some(view) = &self.view {
                    let _ = view.set_bounds(bounds);
                }
            }
            self.bounds = rect;
            self.scale = scale;
        }

        pub fn command(&mut self, command: super::VideoCommand) {
            if let Some(view) = &self.view {
                if matches!(command, super::VideoCommand::ResetSession) {
                    let _ = view.clear_all_browsing_data();
                } else if let Some(script) = command.script() {
                    let _ = view.evaluate_script(script);
                }
            }
        }
        pub fn playback(&mut self, now: f64) -> Option<Option<super::WebPlayback>> {
            let view = self.view.as_ref()?;
            let current = view.url().ok()?;
            let url = reqwest::Url::parse(&current).ok()?;
            if !matches!(
                url.host_str(),
                Some("music.youtube.com" | "www.youtube.com" | "youtube.com")
            ) {
                return Some(None);
            }
            let id = super::video_id(&url);
            let (tx, rx) = self.metadata.get_or_insert_with(std::sync::mpsc::channel);
            let mut result = None;
            while let Ok((expected, raw)) = rx.try_recv() {
                if Some(expected.as_str()) == id.as_deref() {
                    result = Some(super::WebPlayback::parse(&raw));
                }
            }
            if now - self.sampled >= 2. {
                self.sampled = now;
                if let Some(expected) = id {
                    let tx = tx.clone();
                    let script = r#"(()=>{const v=document.querySelector('video');const id=new URL(location.href).searchParams.get('v')||(location.pathname.startsWith('/shorts/')?location.pathname.split('/')[2]:null);if(!v||!id||document.querySelector('.ad-showing'))return null;const title=(document.querySelector('h1.ytd-watch-metadata yt-formatted-string')?.textContent||document.title.replace(/ - YouTube( Music)?$/,'' )).trim().slice(0,400);const artist=(document.querySelector('#channel-name a')?.textContent||document.querySelector('ytmusic-player-bar .byline')?.textContent||'').trim().slice(0,400);return {id,title,artist,position_ms:Math.max(0,Math.floor(v.currentTime*1000)),duration_ms:Number.isFinite(v.duration)?Math.floor(v.duration*1000):0,playing:!v.paused&&!v.ended,paused:v.paused&&!v.ended};})()"#;
                    let _ = view.evaluate_script_with_callback(script, move |raw| {
                        let _ = tx.send((expected.clone(), raw));
                    });
                } else {
                    result = Some(None);
                }
            }
            result
        }

        /// Only cookies created in Lume's own WebView profile, scoped by WebView2 to YouTube.
        pub fn session_cookie(&mut self, now: f64) -> Option<Option<String>> {
            if now - self.checked < 3. {
                return None;
            }
            self.checked = now;
            let view = self.view.as_ref()?;
            let url = view.url().ok()?;
            let parsed = reqwest::Url::parse(&url).ok()?;
            if !matches!(
                parsed.host_str(),
                Some("music.youtube.com" | "www.youtube.com" | "youtube.com")
            ) {
                return None;
            }
            let cookies = view.cookies_for_url("https://music.youtube.com/").ok()?;
            let values: Vec<_> = cookies
                .iter()
                .filter(|c| c.secure() == Some(true))
                .filter(|c| {
                    c.domain().is_some_and(|d| {
                        d.trim_start_matches('.') == "youtube.com"
                            || d.trim_start_matches('.') == "music.youtube.com"
                    })
                })
                .map(|c| format!("{}={}", c.name(), c.value()))
                .collect();
            let connected = cookies.iter().any(|c| {
                matches!(
                    c.name(),
                    "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID"
                ) && !c.value().is_empty()
            });
            Some(connected.then(|| values.join("; ")))
        }

        pub fn take_slot(ctx: &mut rust_glass::Context) -> Option<(String, Rect)> {
            let slot = ctx.get(Id::new(SLOT));
            ctx.set(Id::new(SLOT), None::<(String, Rect)>);
            slot
        }
    }
}

/// Navigation stays on Google's first-party pages; credentials remain in WebView2.
pub fn allowed_navigation(raw: &str) -> bool {
    let Ok(url) = Url::parse(raw) else {
        return false;
    };
    url.scheme() == "https"
        && url.port().is_none()
        && url.username().is_empty()
        && url.password().is_none()
        && matches!(
            url.host_str(),
            Some(
                "www.youtube.com"
                    | "youtube.com"
                    | "music.youtube.com"
                    | "accounts.google.com"
                    | "consent.youtube.com"
                    | "consent.google.com"
            )
        )
}
pub fn destination(raw: &str) -> Option<String> {
    if let Ok(url) = Url::parse(raw) {
        return allowed_navigation(raw).then(|| url.to_string());
    }
    if raw.len() == 11
        && raw
            .bytes()
            .all(|b| b.is_ascii_alphanumeric() || b"-_".contains(&b))
    {
        return Some(format!("https://www.youtube.com/watch?v={raw}"));
    }
    None
}
#[cfg(test)]
mod navigation_tests {
    use super::*;
    #[test]
    fn first_party_web_pages_only() {
        for url in [
            "https://www.youtube.com/",
            "https://www.youtube.com/results?search_query=test",
            "https://accounts.google.com/ServiceLogin",
        ] {
            assert!(destination(url).is_some());
        }
        for url in [
            "http://youtube.com",
            "https://youtube.com.evil.example",
            "https://user@youtube.com",
            "file:///tmp/page",
        ] {
            assert!(destination(url).is_none());
        }
        assert_eq!(
            destination("a1_b2-c3d4e").as_deref(),
            Some("https://www.youtube.com/watch?v=a1_b2-c3d4e")
        );
    }
}

#[derive(Clone, Copy, Default)]
pub enum VideoCommand {
    #[default]
    None,
    Toggle,
    Back,
    Forward,
    Slower,
    Faster,
    ResetSession,
}
impl VideoCommand {
    pub fn script(self) -> Option<&'static str> {
        match self {
            Self::Toggle=>Some("(()=>{const v=document.querySelector('video');if(v){if(v.paused)v.play().catch(()=>{});else v.pause();}})()"),
            Self::Back=>Some("(()=>{const v=document.querySelector('video');if(v)v.currentTime=Math.max(0,v.currentTime-10);})()"),
            Self::Forward=>Some("(()=>{const v=document.querySelector('video');if(v&&Number.isFinite(v.duration))v.currentTime=Math.min(v.duration,v.currentTime+10);})()"),
            Self::Slower=>Some("(()=>{const v=document.querySelector('video');if(v)v.playbackRate=Math.max(0.25,v.playbackRate-0.25);})()"),
            Self::Faster=>Some("(()=>{const v=document.querySelector('video');if(v)v.playbackRate=Math.min(3,v.playbackRate+0.25);})()"),
            _=>None,
        }
    }
}

#[derive(Clone, serde::Deserialize)]
pub struct WebPlayback {
    pub id: String,
    pub title: String,
    pub artist: String,
    pub position_ms: u64,
    pub duration_ms: u64,
    pub playing: bool,
    pub paused: bool,
}
impl WebPlayback {
    pub fn parse(raw: &str) -> Option<Self> {
        if raw.len() > 8192 {
            return None;
        }
        let sample: Self = serde_json::from_str(raw).ok()?;
        if sample.id.len() != 11
            || !sample
                .id
                .bytes()
                .all(|b| b.is_ascii_alphanumeric() || b"_-".contains(&b))
            || sample.title.len() > 2048
            || sample.artist.len() > 2048
            || sample.duration_ms > 86400000
            || sample.position_ms > 86400000
            || (sample.playing && sample.paused)
        {
            return None;
        }
        Some(sample)
    }
    pub fn track(&self) -> rustify_core::catalog::Track {
        rustify_core::catalog::Track {
            uri: format!("ytm:track:{}", self.id),
            title: self.title.clone(),
            artist_names: self.artist.clone(),
            duration_ms: self.duration_ms,
            art: rustify_core::catalog::ImageSet {
                sources: vec![rustify_core::catalog::ImageSource {
                    url: format!("https://i.ytimg.com/vi/{}/hqdefault.jpg", self.id),
                    ..Default::default()
                }],
            },
            youtube_video: true,
            ..Default::default()
        }
    }
}
#[cfg(test)]
mod playback_tests {
    use super::*;
    #[test]
    fn web_metadata_is_bounded_and_keeps_youtube_source() {
        let raw = r#"{"id":"a1_b2-c3d4e","title":"Synthetic video","artist":"Synthetic channel","position_ms":2000,"duration_ms":90000,"playing":true,"paused":false}"#;
        let sample = WebPlayback::parse(raw).unwrap();
        assert_eq!(sample.track().uri, "ytm:track:a1_b2-c3d4e");
        assert!(WebPlayback::parse(&raw.replace("a1_b2-c3d4e", "file:///private")).is_none());
        assert!(WebPlayback::parse(&raw.replace("90000", "999999999")).is_none());
        assert!(WebPlayback::parse(&"x".repeat(8193)).is_none());
    }
}
