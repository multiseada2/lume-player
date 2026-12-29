//! YouTube browsing and synchronized clips share one Lume video window.
use super::*;

pub fn draw_button(desk: &Desk, ui: &mut Ui, track: &Track) {
    #[cfg(windows)]
    if desk
        .audio
        .now_playing
        .as_ref()
        .is_some_and(|now| now.uri == track.uri)
        && track.youtube_clip_url().is_some()
    {
        let area = row(ui, 38.);
        if pill(
            ui,
            "sync-youtube-clip",
            area,
            tr("Sync music video"),
            Some(Icon::Photo),
            false,
        ) {
            ui.ctx
                .set(Id::new("sync-youtube-clip"), Some(track.uri.clone()));
        }
    }
    #[cfg(not(windows))]
    let _ = (desk, ui, track);
}

#[cfg(any(windows, test))]
fn video_navigation(target: &str) -> bool {
    reqwest::Url::parse(target).is_ok_and(|url| {
        url.origin().ascii_serialization() == "https://www.youtube.com"
            && url.username().is_empty()
            && url.password().is_none()
    })
}

#[test]
fn restrict_video_window_to_youtube() {
    assert!(video_navigation(
        "https://www.youtube.com/results?search_query=lume"
    ));
    for url in [
        "https://www.youtube.com.example.org/",
        "https://www.youtube.com@other.com",
        "https://www.youtube.com:8000/",
        "http://www.youtube.com/",
        "javascript:alert(1)",
    ] {
        assert!(!video_navigation(url));
    }
}

// Match the request destination, never an ad URL nested in a search query.
#[cfg(any(windows, test))]
fn video_ad(raw: &str) -> bool {
    let Ok(url) = reqwest::Url::parse(raw) else {
        return false;
    };
    if url.scheme() != "https" {
        return false;
    }
    let Some(host) = url.host_str() else {
        return false;
    };
    let domain = |name: &str| {
        host == name
            || host
                .strip_suffix(name)
                .is_some_and(|prefix| prefix.ends_with('.'))
    };
    domain("doubleclick.net")
        || domain("googlesyndication.com")
        || domain("googleadservices.com")
        || matches!(host, "ads.youtube.com" | "adservice.google.com")
        || (matches!(host, "www.youtube.com" | "www.google.com")
            && url.path().starts_with("/pagead/"))
}

#[test]
fn video_filter_is_scoped_to_ad_endpoints() {
    for url in [
        "https://www.youtube.com/pagead/view",
        "https://googleads.g.doubleclick.net/test",
        "https://pagead2.googlesyndication.com/test",
    ] {
        assert!(video_ad(url));
    }
    for url in [
        "https://www.youtube.com/watch?v=example",
        "https://www.youtube.com/results?q=/pagead/",
        "https://accounts.google.com/",
        "https://notdoubleclick.net/",
        "https://example.googlevideo.com/videoplayback",
    ] {
        assert!(!video_ad(url));
    }
}

#[cfg(windows)]
pub mod native {
    use super::*;
    use rust_glass::winit::{
        dpi::LogicalSize, event::WindowEvent, event_loop::ActiveEventLoop, window::WindowId,
    };
    use wry::{NewWindowResponse, WebView, WebViewBuilder};

    // Register before the first network navigation. No browser-wide extension,
    // history collection, third-party rule downloads or changes to the login view.
    fn attach_filter(view: &WebView) -> webview_windows_core::Result<()> {
        use webview2_com::{
            take_pwstr, Microsoft::Web::WebView2::Win32::COREWEBVIEW2_WEB_RESOURCE_CONTEXT_ALL,
            WebResourceRequestedEventHandler,
        };
        use webview_windows_core::{w, PCWSTR, PWSTR};
        use wry::WebViewExtWindows;
        let web = view.webview();
        let environment = view.environment();
        unsafe {
            for pattern in [
                "https://*doubleclick.net/*",
                "https://*googlesyndication.com/*",
                "https://*googleadservices.com/*",
                "https://ads.youtube.com/*",
                "https://adservice.google.com/*",
                "https://www.youtube.com/pagead/*",
                "https://www.google.com/pagead/*",
            ] {
                let wide: Vec<u16> = pattern.encode_utf16().chain(Some(0)).collect();
                web.AddWebResourceRequestedFilter(
                    PCWSTR(wide.as_ptr()),
                    COREWEBVIEW2_WEB_RESOURCE_CONTEXT_ALL,
                )?;
            }
            let handler = WebResourceRequestedEventHandler::create(Box::new(move |_, event| {
                let Some(event) = event else { return Ok(()) };
                let mut uri = PWSTR::null();
                event.Request()?.Uri(&mut uri)?;
                if video_ad(&take_pwstr(uri)) {
                    let empty = environment.CreateWebResourceResponse(
                        None,
                        204,
                        w!("No Content"),
                        w!("Cache-Control: no-store"),
                    )?;
                    event.SetResponse(&empty)?;
                }
                Ok(())
            }));
            let mut token = 0;
            web.add_WebResourceRequested(&handler, &mut token)?;
        }
        Ok(())
    }

    struct ClipWindow {
        view: WebView,
        window: Window,
        sync: Option<(String, u64)>,
        sampled: Instant,
    }

    #[derive(Default)]
    pub struct Clip {
        window: Option<ClipWindow>,
        pending: Option<String>,
        failed: bool,
        pub browse: Option<String>,
    }

    impl Clip {
        pub fn request(&mut self, request: Option<String>) {
            if request.is_some() {
                self.pending = request;
            }
        }

        pub fn event(&mut self, id: WindowId, event: &WindowEvent) {
            if self.window.as_ref().is_some_and(|w| w.window.id() == id)
                && matches!(event, WindowEvent::CloseRequested | WindowEvent::Destroyed)
            {
                self.window = None;
            }
        }

        pub fn take_error(&mut self) -> bool {
            std::mem::take(&mut self.failed)
        }

        // Return true only once the independent player is open, so the host
        // can pause music without interrupting playback on a failed launch.
        pub fn service(
            &mut self,
            event_loop: &ActiveEventLoop,
            audio: &rustify_player::PlayerState,
            speed: f32,
            filter_ads: bool,
            login: &mut youtube_login::native::Login,
        ) -> bool {
            let track = audio.now_playing.as_ref();
            if let Some((uri, generation)) = self.window.as_ref().and_then(|w| w.sync.as_ref()) {
                if track.is_none_or(|track| track.uri != *uri)
                    || audio.playback_generation != *generation
                {
                    self.window = None;
                }
            }
            if let Some(query) = self.browse.take() {
                let mut destination = reqwest::Url::parse("https://www.youtube.com/").unwrap();
                if !query.is_empty() {
                    destination.set_path("/results");
                    destination
                        .query_pairs_mut()
                        .append_pair("search_query", &query);
                }
                self.pending = None;
                if let Some(existing) = self.window.as_ref().filter(|w| w.sync.is_none()) {
                    if existing.view.load_url(destination.as_str()).is_err() {
                        self.failed = true;
                        return false;
                    }
                    existing.window.set_minimized(false);
                    existing.window.focus_window();
                } else if self
                    .open(event_loop, login, filter_ads, None, destination.as_str())
                    .is_err()
                {
                    self.failed = true;
                    return false;
                }
                return true;
            }
            if let Some(request) = self.pending.take() {
                if let Some(track) = track.filter(|track| track.uri == request) {
                    if let Some(existing) = self.window.as_ref().filter(|w| w.sync.is_some()) {
                        existing.window.set_minimized(false);
                        existing.window.focus_window();
                    } else if self
                        .open(
                            event_loop,
                            login,
                            filter_ads,
                            Some((track, audio.playback_generation)),
                            "",
                        )
                        .is_err()
                    {
                        self.failed = true;
                    }
                }
            }
            let Some(window) = self.window.as_mut() else {
                return false;
            };
            if window.sync.is_none()
                || window.sampled.elapsed() < Duration::from_millis(450)
                || audio.audio_loading
            {
                return false;
            }
            window.sampled = Instant::now();
            let position = audio.position_ms as f64 / 1000.;
            let playing = audio.is_playing();
            let speed = speed.clamp(0.5, 2.);
            // Let any pre-roll complete normally before seeking the main video.
            let script = format!(
                r#"(()=>{{
                const media = document.querySelector('#movie_player video');
                if (!media) return;
                media.muted = true;
                if (document.querySelector('#movie_player.ad-showing, #movie_player.ad-interrupting')) return;
                if (!Number.isFinite(media.duration) || media.duration <= 0) return;
                const t = Math.min({position}, Math.max(0, media.duration - 0.1));
                if (Math.abs(media.currentTime - t) > ({playing} ? 1.2 : 0.25) && !media.seeking) {{
                    media.currentTime = t;
                }}
                if (media.playbackRate !== {speed}) media.playbackRate = {speed};
                if ({playing} && media.paused) media.play().catch(() => {{}});
                if (!{playing} && !media.paused) media.pause();
            }})()"#
            );
            let _ = window.view.evaluate_script(&script);
            false
        }

        fn open(
            &mut self,
            event_loop: &ActiveEventLoop,
            login: &mut youtube_login::native::Login,
            filter_ads: bool,
            clip: Option<(&Track, u64)>,
            destination: &str,
        ) -> Result<(), Box<dyn std::error::Error>> {
            let (url, title) = match clip {
                Some((track, _)) => (
                    track.youtube_clip_url().ok_or("Missing video")?,
                    track.title.as_str(),
                ),
                None => (destination.to_owned(), tr("Videos")),
            };
            if !video_navigation(&url) {
                return Err("Invalid video URL".into());
            }
            let window = event_loop.create_window(
                Window::default_attributes()
                    .with_title(format!("Lume · {title}"))
                    .with_window_icon(crate::chrome::window_icon())
                    .with_inner_size(LogicalSize::new(1080., 680.))
                    .with_visible(false),
            )?;
            let allowed = clip.map(|_| url.clone());
            let mut builder = WebViewBuilder::new_with_web_context(login.web_context())
                .with_devtools(false)
                .with_download_started_handler(|_, _| false)
                .with_background_color((19, 15, 32, 255))
                .with_navigation_handler(move |target| match &allowed {
                    Some(url) => target == *url,
                    None => video_navigation(&target),
                })
                .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                .with_initialization_script(
                    include_str!("video_theme.js")
                        .replace("/*FILTER*/false", if filter_ads { "true" } else { "false" }),
                );
            if clip.is_some() {
                builder = builder.with_initialization_script("document.addEventListener('play', e => { if(e.target instanceof HTMLVideoElement) e.target.muted = true; }, true);");
            }
            let view = builder.build(&window)?;
            if filter_ads {
                attach_filter(&view)?;
            }
            view.load_url(&url)?;
            window.set_visible(true);
            self.window = Some(ClipWindow {
                window,
                view,
                sync: clip.map(|(track, generation)| (track.uri.clone(), generation)),
                sampled: Instant::now(),
            });
            Ok(())
        }
    }
}
