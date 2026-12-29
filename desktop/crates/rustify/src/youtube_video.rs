use reqwest::Url;

pub const GOOGLE_LOGIN:&str="https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F";
#[cfg(any(windows, test))]
fn account_context(raw: &str) -> Option<(bool, u8, Option<String>)> {
    if raw.len() > 256 {
        return None;
    }
    serde_json::from_str(raw).ok()
}
#[cfg(test)]
#[test]
fn account_routing_ignores_incomplete_navigation() {
    assert_eq!(account_context("null"), None);
    assert_eq!(account_context("[null,0,null]"), None);
    assert_eq!(account_context("[false,0,null]"), Some((false, 0, None)));
    assert_eq!(
        account_context(r#"[true,2,"123456"]"#),
        Some((true, 2, Some("123456".into())))
    );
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
        account: Option<std::sync::mpsc::Receiver<(String, String)>>,
    }

    impl Player {
        pub fn update(&mut self, window: &Window, slot: Option<(String, Rect)>, scale: f32) {
            let Some((id, rect)) = slot else {
                if self.current.as_deref() == Some(super::GOOGLE_LOGIN) {
                    self.current = None;
                }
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

        pub fn command(
            &mut self,
            window: &Window,
            command: super::VideoCommand,
        ) -> wry::Result<()> {
            match command {
                super::VideoCommand::None => Ok(()),
                super::VideoCommand::RestartLogin => {
                    self.account = None;
                    if let Some(view) = &self.view {
                        view.load_url(super::GOOGLE_LOGIN)?;
                    }
                    Ok(())
                }
                super::VideoCommand::ResetSession => {
                    self.account = None;
                    self.current = None;
                    if self.view.is_none() {
                        let context = self.context.get_or_insert_with(|| {
                            wry::WebContext::new(Some(
                                rustify_core::user_data::data_dir().join("youtube-webview"),
                            ))
                        });
                        self.view = Some(
                            WebViewBuilder::new_with_web_context(context)
                                .with_url("about:blank")
                                .with_visible(false)
                                .with_navigation_handler(|url| allowed_navigation(&url))
                                .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                                .build_as_child(window)?,
                        );
                    }
                    if let Some(view) = &self.view {
                        view.load_url("about:blank")?;
                        view.clear_all_browsing_data()?;
                    }
                    Ok(())
                }
            }
        }

        /// Use the active YouTube channel, including delegated brand channels.
        /// Only WebView2 reads cookies. The script returns non-secret routing fields.
        pub fn session_cookie(
            &mut self,
            now: f64,
        ) -> Option<Option<rustify_core::ytm::session::WebAccount>> {
            let view = self.view.as_ref()?;
            let url = view.url().ok()?;
            let parsed = reqwest::Url::parse(&url).ok()?;
            if !super::allowed_navigation(&url)
                || !matches!(
                    parsed.host_str(),
                    Some("music.youtube.com" | "www.youtube.com" | "youtube.com")
                )
            {
                self.account = None;
                return None;
            }
            if let Some(rx) = &self.account {
                if let Ok((source, raw)) = rx.try_recv() {
                    self.account = None;
                    if source != url {
                        self.checked = now - 3.;
                        return None;
                    }
                    let (logged, index, channel) = super::account_context(&raw)?;
                    if !logged {
                        return Some(None);
                    }
                    let cookies = view.cookies_for_url("https://music.youtube.com/").ok()?;
                    let mut values: Vec<_> = cookies
                        .iter()
                        .filter(|c| {
                            c.domain().is_some_and(|d| {
                                matches!(
                                    d.trim_start_matches('.'),
                                    "youtube.com" | "music.youtube.com"
                                )
                            })
                        })
                        .filter(|c| {
                            matches!(
                                c.name(),
                                "SID"
                                    | "HSID"
                                    | "SSID"
                                    | "APISID"
                                    | "SAPISID"
                                    | "SIDCC"
                                    | "LOGIN_INFO"
                                    | "VISITOR_INFO1_LIVE"
                                    | "CONSENT"
                                    | "SOCS"
                                    | "__Secure-1PSID"
                                    | "__Secure-3PSID"
                                    | "__Secure-1PAPISID"
                                    | "__Secure-3PAPISID"
                                    | "__Secure-1PSIDCC"
                                    | "__Secure-3PSIDCC"
                                    | "__Secure-1PSIDTS"
                                    | "__Secure-3PSIDTS"
                            )
                        })
                        .map(|c| format!("{}={}", c.name(), c.value()))
                        .collect();
                    values.sort();
                    if !values.iter().any(|s| {
                        s.split_once('=').is_some_and(|(k, v)| {
                            matches!(k, "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID")
                                && !v.is_empty()
                        })
                    }) {
                        return None;
                    }
                    return Some(Some(rustify_core::ytm::session::WebAccount {
                        cookie: values.join("; "),
                        index,
                        channel,
                    }));
                }
            }
            if now - self.checked >= 3. {
                self.checked = now;
                let (tx, rx) = std::sync::mpsc::channel();
                let script = r#"(()=>{const c=window.ytcfg;if(!c?.get||document.readyState==='loading')return null;return [c.get('LOGGED_IN'),Number(c.get('SESSION_INDEX')||0),c.get('DELEGATED_SESSION_ID')||null]})()"#;
                view.evaluate_script_with_callback(script, move |raw| {
                    let _ = tx.send((url.clone(), raw));
                })
                .ok()?;
                self.account = Some(rx);
            }
            None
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
    if raw == "about:blank" {
        return true;
    }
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
    allowed_navigation(raw).then(|| raw.to_owned())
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
    }
}

#[derive(Clone, Copy, Default)]
pub enum VideoCommand {
    #[default]
    None,
    ResetSession,
    RestartLogin,
}
