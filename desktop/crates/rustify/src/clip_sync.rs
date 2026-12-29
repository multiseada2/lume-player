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

#[cfg(windows)]
pub mod native {
    use super::*;
    use rust_glass::winit::{
        dpi::LogicalSize, event::WindowEvent, event_loop::ActiveEventLoop, window::WindowId,
    };
    use wry::{NewWindowResponse, WebView, WebViewBuilder};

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
        pub browse: bool,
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
            if std::mem::take(&mut self.browse) {
                self.pending = None;
                if let Some(existing) = self.window.as_ref().filter(|w| w.sync.is_none()) {
                    existing.window.set_minimized(false);
                    existing.window.focus_window();
                } else if self.open(event_loop, login, None).is_err() {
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
                        .open(event_loop, login, Some((track, audio.playback_generation)))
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
            clip: Option<(&Track, u64)>,
        ) -> Result<(), Box<dyn std::error::Error>> {
            let (url, title) = match clip {
                Some((track, _)) => (
                    track.youtube_clip_url().ok_or("Missing video")?,
                    track.title.as_str(),
                ),
                None => ("https://www.youtube.com/".to_owned(), tr("Videos")),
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
                .with_url(url)
                .with_background_color((19, 15, 32, 255))
                .with_navigation_handler(move |target| match &allowed {
                    Some(url) => target == *url,
                    None => video_navigation(&target),
                })
                .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                .with_initialization_script(include_str!("video_theme.js"));
            if clip.is_some() {
                builder = builder.with_initialization_script("document.addEventListener('play', e => { if(e.target instanceof HTMLVideoElement) e.target.muted = true; }, true);");
            }
            let view = builder.build(&window)?;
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
