//! Controls the official video page in a separate window while the local track plays.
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
        uri: String,
        generation: u64,
        sampled: Instant,
    }

    #[derive(Default)]
    pub struct Clip {
        window: Option<ClipWindow>,
        pending: Option<String>,
        failed: bool,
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

        pub fn service(
            &mut self,
            event_loop: &ActiveEventLoop,
            audio: &rustify_player::PlayerState,
            speed: f32,
        ) {
            let track = audio.now_playing.as_ref();
            if self.window.as_ref().is_some_and(|w| {
                track.is_none_or(|track| track.uri != w.uri)
                    || audio.playback_generation != w.generation
            }) {
                self.window = None;
            }
            if let Some(request) = self.pending.take() {
                if let Some(track) = track.filter(|track| track.uri == request) {
                    if let Some(existing) = &self.window {
                        existing.window.focus_window();
                    } else if self
                        .open(event_loop, track, audio.playback_generation)
                        .is_err()
                    {
                        self.failed = true;
                    }
                }
            }
            let Some(window) = self.window.as_mut() else {
                return;
            };
            if window.sampled.elapsed() < Duration::from_millis(450) || audio.audio_loading {
                return;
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
        }

        fn open(
            &mut self,
            event_loop: &ActiveEventLoop,
            track: &Track,
            generation: u64,
        ) -> Result<(), Box<dyn std::error::Error>> {
            let Some(url) = track.youtube_clip_url() else {
                return Ok(());
            };
            let window = event_loop.create_window(
                Window::default_attributes()
                    .with_title(format!("Lume · {}", track.title))
                    .with_inner_size(LogicalSize::new(960., 600.))
                    .with_visible(false),
            )?;
            let allowed = url.clone();
            let view = WebViewBuilder::new()
                .with_url(url)
                .with_navigation_handler(move |target| target == allowed)
                .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                .with_initialization_script("document.addEventListener('play', e => { if(e.target instanceof HTMLVideoElement) e.target.muted = true; }, true);")
                .build(&window)?;
            window.set_visible(true);
            self.window = Some(ClipWindow {
                window,
                view,
                uri: track.uri.clone(),
                generation,
                sampled: Instant::now(),
            });
            Ok(())
        }
    }
}
