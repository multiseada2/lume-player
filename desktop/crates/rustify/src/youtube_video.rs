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
    use rust_glass::{winit::window::Window, Id, Rect};
    use wry::{dpi, http, NewWindowResponse, WebView, WebViewBuilder, WebViewBuilderExtWindows};

    pub const SLOT: &str = "youtube-video-slot";

    #[derive(Default)]
    pub struct Player {
        view: Option<WebView>,
        current: Option<String>,
        bounds: Rect,
        scale: f32,
    }

    impl Player {
        pub fn update(&mut self, window: &Window, slot: Option<(String, Rect)>, scale: f32) {
            let Some((id, rect)) = slot else {
                *self = Self::default();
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
            if self.current.as_deref() != Some(&id) {
                let html = format!(
                    r#"<!doctype html><meta charset="utf-8"><meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body,iframe{{width:100%;height:100%;margin:0;border:0;display:block;background:#101014}}</style><iframe title="YouTube" src="https://www.youtube.com/embed/{id}?autoplay=1" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen></iframe>"#
                );
                self.view = WebViewBuilder::new()
                    .with_https_scheme(true)
                    .with_custom_protocol("lume".into(), move |_, request| {
                        let accepted = request.uri().path() == "/player";
                        http::Response::builder()
                            .status(if accepted { 200 } else { 404 })
                            .header("Content-Type", "text/html; charset=utf-8")
                            .body(
                                if accepted {
                                    html.as_bytes().to_vec()
                                } else {
                                    Vec::new()
                                }
                                .into(),
                            )
                            .expect("valid player response")
                    })
                    .with_url("lume://player.lume-player.github.io/player")
                    .with_navigation_handler(|url| {
                        url == "https://lume.player.lume-player.github.io/player"
                            || url == "lume://player.lume-player.github.io/player"
                    })
                    .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                    .with_bounds(bounds)
                    .build_as_child(window)
                    .inspect_err(|error| eprintln!("Lume YouTube player: {error}"))
                    .ok();
                self.current = Some(id);
            } else if self.bounds != rect || self.scale != scale {
                if let Some(view) = &self.view {
                    let _ = view.set_bounds(bounds);
                }
            }
            self.bounds = rect;
            self.scale = scale;
        }

        pub fn take_slot(ctx: &mut rust_glass::Context) -> Option<(String, Rect)> {
            let slot = ctx.get(Id::new(SLOT));
            ctx.set(Id::new(SLOT), None::<(String, Rect)>);
            slot
        }
    }
}
