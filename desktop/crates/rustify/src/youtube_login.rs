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
pub mod native {
    use super::{account_context, allowed_navigation, GOOGLE_LOGIN};
    use rust_glass::winit::{
        dpi::{LogicalSize, PhysicalSize},
        event::WindowEvent,
        event_loop::ActiveEventLoop,
        window::{Window, WindowId},
    };
    use rustify_core::ytm::session::WebAccount;
    use std::{
        sync::mpsc::{self, Receiver},
        time::{Duration, Instant},
    };
    use wry::{dpi, NewWindowResponse, Rect, WebContext, WebView, WebViewBuilder};

    fn client_bounds(size: PhysicalSize<u32>) -> Rect {
        Rect {
            position: dpi::PhysicalPosition::new(0, 0).into(),
            size: dpi::PhysicalSize::new(size.width.max(1), size.height.max(1)).into(),
        }
    }

    pub enum Outcome {
        Account(WebAccount),
        Cancelled,
        Timeout,
        PageUnavailable,
        Failed,
    }

    struct LoginWindow {
        webview: WebView,
        window: Window,
        started: Instant,
        ready: Receiver<()>,
        has_content: bool,
        returned: Option<(String, Instant)>,
        context_reply: Option<Receiver<String>>,
        checked: Instant,
    }

    #[derive(Default)]
    pub struct Login {
        window: Option<LoginWindow>,
        context: Option<WebContext>,
        command: super::LoginCommand,
        outcome: Option<Outcome>,
    }

    impl Login {
        pub fn request(&mut self, command: super::LoginCommand) {
            if command != super::LoginCommand::None {
                self.command = command;
            }
        }

        pub fn take_outcome(&mut self) -> Option<Outcome> {
            self.outcome.take()
        }

        pub fn event(&mut self, id: WindowId, event: &WindowEvent) {
            let Some(window) = self
                .window
                .as_ref()
                .filter(|window| window.window.id() == id)
            else {
                return;
            };
            match event {
                WindowEvent::CloseRequested | WindowEvent::Destroyed => {
                    self.window = None;
                    self.outcome = Some(Outcome::Cancelled);
                }
                WindowEvent::Resized(size) if size.width > 0 && size.height > 0 => {
                    let _ = window.webview.set_bounds(client_bounds(*size));
                }
                WindowEvent::ScaleFactorChanged { .. } => {
                    let _ = window
                        .webview
                        .set_bounds(client_bounds(window.window.inner_size()));
                }
                _ => {}
            }
        }

        pub fn service(&mut self, event_loop: &ActiveEventLoop) -> bool {
            match std::mem::take(&mut self.command) {
                super::LoginCommand::None => {}
                super::LoginCommand::Open => {
                    if let Some(window) = &self.window {
                        window.window.focus_window();
                    } else if self.open(event_loop, false).is_err() {
                        self.outcome = Some(Outcome::Failed);
                    }
                }
                super::LoginCommand::ResetSession => {
                    self.window = None;
                    let result = self.open(event_loop, true);
                    self.window = None;
                    if result.is_err() {
                        self.outcome = Some(Outcome::Failed);
                    }
                }
            }
            if let Some(window) = self.window.as_mut() {
                window.has_content |= window.ready.try_recv().is_ok();
                if !window.has_content && window.started.elapsed() >= Duration::from_secs(22) {
                    self.window = None;
                    self.outcome = Some(Outcome::PageUnavailable);
                } else if window.started.elapsed() >= Duration::from_secs(180) {
                    self.window = None;
                    self.outcome = Some(Outcome::Timeout);
                } else if let Some(account) = window.account() {
                    self.window = None;
                    self.outcome = Some(Outcome::Account(account));
                }
            }
            self.outcome.is_some()
        }

        fn open(
            &mut self,
            event_loop: &ActiveEventLoop,
            clear: bool,
        ) -> Result<(), Box<dyn std::error::Error>> {
            let window = event_loop.create_window(
                Window::default_attributes()
                    .with_title(crate::i18n::tr("Sign in with Google"))
                    .with_inner_size(LogicalSize::new(680., 720.))
                    .with_min_inner_size(LogicalSize::new(400., 480.))
                    .with_visible(false),
            )?;
            let context = self.context.get_or_insert_with(|| {
                WebContext::new(Some(
                    rustify_core::user_data::data_dir().join("youtube-webview"),
                ))
            });
            let (loaded, ready) = mpsc::channel();
            let bounds = client_bounds(window.inner_size());
            let webview = WebViewBuilder::new_with_web_context(context)
                .with_bounds(bounds)
                .with_visible(false)
                .with_focused(false)
                .with_background_color((255, 255, 255, 255))
                .with_navigation_handler(|url| allowed_navigation(&url))
                .with_new_window_req_handler(|_, _| NewWindowResponse::Deny)
                .with_initialization_script(
                    r#"document.addEventListener('DOMContentLoaded', () => {
                    if (location.protocol === 'https:' && document.body?.childElementCount > 0)
                        window.ipc.postMessage('lume-login-page-ready');
                }, {once: true});"#,
                )
                .with_ipc_handler(move |message| {
                    if message.body() == "lume-login-page-ready"
                        && allowed_navigation(&message.uri().to_string())
                    {
                        let _ = loaded.send(());
                    }
                })
                .with_url("about:blank")
                .build_as_child(&window)?;
            if clear {
                webview.clear_all_browsing_data()?;
            } else {
                window.set_visible(true);
                webview.set_bounds(client_bounds(window.inner_size()))?;
                webview.set_visible(true)?;
                webview.load_url(GOOGLE_LOGIN)?;
                window.focus_window();
                let _ = webview.focus();
            }
            let now = Instant::now();
            self.window = Some(LoginWindow {
                webview,
                window,
                started: now,
                ready,
                has_content: false,
                returned: None,
                context_reply: None,
                checked: now,
            });
            Ok(())
        }
    }

    impl LoginWindow {
        fn account(&mut self) -> Option<WebAccount> {
            let url = self.webview.url().ok()?;
            let parsed = reqwest::Url::parse(&url).ok()?;
            if !allowed_navigation(&url)
                || !matches!(
                    parsed.host_str(),
                    Some("music.youtube.com" | "www.youtube.com" | "youtube.com")
                )
            {
                self.returned = None;
                self.context_reply = None;
                return None;
            }
            let changed = self
                .returned
                .as_ref()
                .is_none_or(|(previous, _)| previous != &url);
            if changed {
                self.returned = Some((url, Instant::now()));
                let (tx, rx) = mpsc::channel();
                let script = r#"(()=>{const c=window.ytcfg;if(!c?.get)return null;return [c.get('LOGGED_IN'),Number(c.get('SESSION_INDEX')||0),c.get('DELEGATED_SESSION_ID')||null]})()"#;
                let _ = self
                    .webview
                    .evaluate_script_with_callback(script, move |raw| {
                        let _ = tx.send(raw);
                    });
                self.context_reply = Some(rx);
            }
            let context = self
                .context_reply
                .as_ref()
                .and_then(|rx| rx.try_recv().ok())
                .and_then(|raw| account_context(&raw));
            let elapsed = self.returned.as_ref()?.1.elapsed();
            if let Some(context) = context {
                self.context_reply = None;
                if context.0 {
                    return read_account(&self.webview, context.1, context.2);
                }
            }
            if elapsed < Duration::from_secs(2)
                || self.checked.elapsed() < Duration::from_millis(750)
            {
                return None;
            }
            self.checked = Instant::now();
            // As in Aeri, use the signed-in service cookie after the return navigation.
            // The application verifies it with the account profile before reporting success.
            let index = parsed
                .query_pairs()
                .find(|(key, _)| key == "authuser")
                .and_then(|(_, value)| value.parse::<u8>().ok())
                .filter(|index| *index < 100)
                .unwrap_or_default();
            read_account(&self.webview, index, None)
        }
    }

    fn read_account(webview: &WebView, index: u8, channel: Option<String>) -> Option<WebAccount> {
        let cookies = webview.cookies_for_url("https://music.youtube.com/").ok()?;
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
                matches!(k, "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID") && !v.is_empty()
            })
        }) {
            return None;
        }
        Some(WebAccount {
            cookie: values.join("; "),
            index,
            channel,
        })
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
                    | "accounts.youtube.com"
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
            "https://accounts.youtube.com/accounts/SetSID",
        ] {
            assert!(destination(url).is_some());
        }
        for url in [
            "http://youtube.com",
            "https://youtube.com.evil.example",
            "https://accounts.youtube.com.evil.example/accounts/SetSID",
            "https://accounts.youtube.com@evil.example/accounts/SetSID",
            "https://user@youtube.com",
            "file:///tmp/page",
        ] {
            assert!(destination(url).is_none());
        }
    }
}

#[derive(Clone, Copy, Default, PartialEq, Eq)]
pub enum LoginCommand {
    #[default]
    None,
    ResetSession,
    Open,
}
