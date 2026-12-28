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
    use wry::{dpi, NewWindowResponse, WebView, WebViewBuilder};
    use super::{destination, allowed_navigation};

    pub const SLOT: &str = "youtube-video-slot";

    #[derive(Default)]
    pub struct Player {
        view: Option<WebView>,
        current: Option<String>,
        context: Option<wry::WebContext>,
        bounds: Rect,
        scale: f32,
    }

    impl Player {
        pub fn update(&mut self, window: &Window, slot: Option<(String, Rect)>, scale: f32) {
            let Some((id, rect)) = slot else {
                if let Some(view) = &self.view { let _ = view.set_visible(false); }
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
                        if view.load_url(&target).is_ok() { self.current = Some(id); }
                    }
                }
                self.bounds = rect;
                self.scale = scale;
                return;
            }
            if self.current.as_deref() != Some(&id) {
                let target = destination(&id).unwrap_or_else(|| "https://www.youtube.com/".into());
                let context = self.context.get_or_insert_with(|| wry::WebContext::new(Some(rustify_core::user_data::data_dir().join("youtube-webview"))));
                self.view = WebViewBuilder::new_with_web_context(context)
                    .with_url(&target)
                    .with_navigation_handler(|url| allowed_navigation(&url))
                    .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                    .with_bounds(bounds)
                    .build_as_child(window)
                    .inspect_err(|error| eprintln!("Lume YouTube player: {error}"))
                    .ok();
                if self.view.is_some() { self.current = Some(id); }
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

/// Navigation stays on Google's first-party pages; credentials remain in WebView2.
pub fn allowed_navigation(raw: &str) -> bool {
    let Ok(url) = Url::parse(raw) else { return false; };
    url.scheme() == "https" && url.port().is_none() && url.username().is_empty() && url.password().is_none()
        && matches!(url.host_str(), Some("www.youtube.com" | "youtube.com" | "music.youtube.com" | "accounts.google.com" | "consent.youtube.com" | "consent.google.com"))
}
pub fn destination(raw: &str) -> Option<String> {
    if let Ok(url) = Url::parse(raw) {
        return allowed_navigation(raw).then(|| url.to_string());
    }
    if raw.len() == 11 && raw.bytes().all(|b| b.is_ascii_alphanumeric() || b"-_".contains(&b)) {
        return Some(format!("https://www.youtube.com/watch?v={raw}"));
    }
    None
}
#[cfg(test)]
mod navigation_tests {
    use super::*;
    #[test] fn first_party_web_pages_only() {
        for url in ["https://www.youtube.com/", "https://www.youtube.com/results?search_query=test", "https://accounts.google.com/ServiceLogin"] { assert!(destination(url).is_some()); }
        for url in ["http://youtube.com", "https://youtube.com.evil.example", "https://user@youtube.com", "file:///tmp/page"] { assert!(destination(url).is_none()); }
        assert_eq!(destination("a1_b2-c3d4e").as_deref(),Some("https://www.youtube.com/watch?v=a1_b2-c3d4e"));
    }
}
