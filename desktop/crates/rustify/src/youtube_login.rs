use reqwest::Url;

pub const GOOGLE_LOGIN:&str="https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F";
#[cfg(any(windows, test))]
fn account_context(raw: &str) -> Option<(bool, u8, Option<String>)> {
    if raw.len() > 256 {
        return None;
    }
    serde_json::from_str(raw).ok()
}
// An existing cookie can belong to a different account in the chooser.
#[cfg(any(windows, test))]
fn fresh_session(before: &Option<Option<String>>, cookie: &str) -> bool {
    let signed_id = |value: &str| {
        value
            .split(';')
            .map(str::trim)
            .find_map(|pair| {
                pair.strip_prefix("SAPISID=")
                    .or_else(|| pair.strip_prefix("__Secure-1PAPISID="))
                    .or_else(|| pair.strip_prefix("__Secure-3PAPISID="))
            })
            .map(str::to_owned)
    };
    let Some(current) = signed_id(cookie) else {
        return false;
    };
    before
        .as_ref()
        .is_some_and(|prior| prior.as_deref().and_then(signed_id).as_ref() != Some(&current))
}

#[test]
fn first_login_can_finish_during_google_redirect() {
    assert!(fresh_session(&Some(None), "SAPISID=new"));
    assert!(!fresh_session(&None, "SAPISID=new"));
    assert!(!fresh_session(
        &Some(Some("SAPISID=old; SIDCC=a".into())),
        "SAPISID=old; SIDCC=b"
    ));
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
    use webview2_com::{
        take_pwstr, GetCookiesCompletedHandler,
        Microsoft::Web::WebView2::Win32::{ICoreWebView2CookieList, ICoreWebView2_2},
    };
    use webview_windows_core::{Interface, PCWSTR, PWSTR};
    use wry::{
        dpi, NewWindowResponse, Rect, WebContext, WebView, WebViewBuilder, WebViewExtWindows,
    };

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
        redirect: Receiver<String>,
        has_content: bool,
        returned: Option<(String, Instant)>,
        context_reply: Option<Receiver<String>>,
        cookie_reply: Option<(Instant, Receiver<Option<String>>)>,
        routing: Option<(u8, Option<String>)>,
        baseline_read: Option<Receiver<Option<String>>>,
        baseline: Option<Option<String>>,
        verified: Option<Receiver<Option<WebAccount>>>,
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
        pub fn web_context(&mut self) -> &mut WebContext {
            self.context.get_or_insert_with(|| {
                WebContext::new(Some(
                    rustify_core::user_data::data_dir().join("youtube-webview"),
                ))
            })
        }

        pub fn request(&mut self, command: super::LoginCommand) {
            if command != super::LoginCommand::None {
                self.command = command;
            }
        }

        pub fn is_open(&self) -> bool {
            self.window.is_some()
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

        pub fn service(
            &mut self,
            event_loop: &ActiveEventLoop,
            client: Option<&rustify_core::YtmClient>,
        ) -> bool {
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
                if let Ok(url) = window.redirect.try_recv() {
                    let _ = window.webview.load_url(&url);
                }
                window.has_content |= window.ready.try_recv().is_ok();
                if !window.has_content && window.started.elapsed() >= Duration::from_secs(22) {
                    self.window = None;
                    self.outcome = Some(Outcome::PageUnavailable);
                } else if window.started.elapsed() >= Duration::from_secs(180) {
                    self.window = None;
                    self.outcome = Some(Outcome::Timeout);
                } else if let Some(account) = window.account(client) {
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
                    .with_title(format!("Lume · {}", crate::i18n::tr("Sign in with Google")))
                    .with_window_icon(crate::chrome::window_icon())
                    .with_inner_size(LogicalSize::new(680., 720.))
                    .with_min_inner_size(LogicalSize::new(400., 480.))
                    .with_visible(false),
            )?;
            let context = self.web_context();
            let (loaded, ready) = mpsc::channel();
            let (navigate, redirect) = mpsc::sync_channel(1);
            let bounds = client_bounds(window.inner_size());
            let webview = WebViewBuilder::new_with_web_context(context)
                .with_devtools(false)
                .with_download_started_handler(|_, _| false)
                .with_bounds(bounds)
                .with_visible(false)
                .with_focused(false)
                .with_background_color((255, 255, 255, 255))
                .with_navigation_handler(|url| allowed_navigation(&url))
                .with_new_window_req_handler(move |url, _| {
                    if url != "about:blank" && allowed_navigation(&url) {
                        let _ = navigate.try_send(url);
                    }
                    NewWindowResponse::Deny
                })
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
            let baseline_read = request_cookies(&webview);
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
                redirect,
                has_content: false,
                returned: None,
                context_reply: None,
                cookie_reply: None,
                routing: None,
                baseline_read,
                baseline: None,
                verified: None,
                checked: now,
            });
            Ok(())
        }
    }

    impl LoginWindow {
        fn account(&mut self, client: Option<&rustify_core::YtmClient>) -> Option<WebAccount> {
            if let Some(rx) = &self.baseline_read {
                if let Ok(initial) = rx.try_recv() {
                    self.baseline = Some(initial);
                    self.baseline_read = None;
                }
            }
            if let Some(rx) = &self.verified {
                match rx.try_recv() {
                    Ok(Some(account)) => return Some(account),
                    Err(mpsc::TryRecvError::Empty) => return None,
                    _ => self.verified = None,
                }
            }
            let url = self.webview.url().ok()?;
            let parsed = reqwest::Url::parse(&url).ok()?;
            let music_page = matches!(
                parsed.host_str(),
                Some("music.youtube.com" | "www.youtube.com" | "youtube.com")
            );
            let handoff = parsed.host_str() == Some("accounts.youtube.com")
                && parsed.path().eq_ignore_ascii_case("/accounts/SetSID");
            if !allowed_navigation(&url) || parsed.scheme() != "https" {
                self.returned = None;
                self.context_reply = None;
                self.cookie_reply = None;
                self.routing = None;
                return None;
            }
            let changed = self
                .returned
                .as_ref()
                .is_none_or(|(previous, _)| previous != &url);
            if changed {
                self.returned = Some((url, Instant::now()));
                self.routing = None;
                self.context_reply = None;
            }
            if music_page
                && self.routing.is_none()
                && self.context_reply.is_none()
                && self.checked.elapsed() >= Duration::from_millis(750)
            {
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
                .and_then(|rx| rx.try_recv().ok());
            let elapsed = self.returned.as_ref()?.1.elapsed();
            if let Some(context) = context {
                self.context_reply = None;
                if let Some(context) = account_context(&context).filter(|c| c.0) {
                    self.routing = Some((context.1, context.2));
                }
            }
            if let Some((started, receiver)) = &self.cookie_reply {
                match receiver.try_recv() {
                    Ok(Some(cookie)) => {
                        let (index, channel) = self.routing.clone().unwrap_or_else(|| {
                            let index = parsed
                                .query_pairs()
                                .find(|(key, _)| key == "authuser")
                                .and_then(|(_, value)| value.parse::<u8>().ok())
                                .filter(|index| *index < 100)
                                .unwrap_or_default();
                            (index, None)
                        });
                        let fresh = super::fresh_session(&self.baseline, &cookie);
                        let account = WebAccount {
                            cookie,
                            index,
                            channel,
                        };
                        self.cookie_reply = None;
                        if music_page || handoff {
                            return Some(account);
                        }
                        if fresh {
                            let client = client?.clone();
                            let (tx, rx) = mpsc::channel();
                            self.verified = Some(rx);
                            self.checked = Instant::now();
                            tokio::spawn(async move {
                                let result = tokio::time::timeout(
                                    Duration::from_secs(8),
                                    rustify_core::ytm::catalog::verify_account_channel(
                                        &client, &account,
                                    ),
                                )
                                .await;
                                let _ = tx.send(matches!(result, Ok(Ok(()))).then_some(account));
                            });
                        }
                        return None;
                    }
                    Err(mpsc::TryRecvError::Empty)
                        if started.elapsed() < Duration::from_secs(4) =>
                    {
                        return None
                    }
                    _ => self.cookie_reply = None,
                }
            }
            if (self.routing.is_some()
                || elapsed >= Duration::from_secs(2)
                || self.started.elapsed() >= Duration::from_secs(4))
                && self.checked.elapsed() >= Duration::from_millis(750)
            {
                self.checked = Instant::now();
                self.cookie_reply =
                    request_cookies(&self.webview).map(|reply| (self.checked, reply));
            }
            None
        }
    }

    /// WebView2 performs the read asynchronously; its failure cannot block the window loop.
    fn request_cookies(webview: &WebView) -> Option<Receiver<Option<String>>> {
        let (tx, rx) = mpsc::channel();
        let webview = webview.webview().cast::<ICoreWebView2_2>().ok()?;
        let origin: Vec<u16> = "https://music.youtube.com/"
            .encode_utf16()
            .chain(Some(0))
            .collect();
        unsafe {
            webview
                .CookieManager()
                .ok()?
                .GetCookies(
                    PCWSTR(origin.as_ptr()),
                    &GetCookiesCompletedHandler::create(Box::new(move |status, list| {
                        let cookie = status.ok().and_then(|()| list).and_then(collect_cookies);
                        let _ = tx.send(cookie);
                        Ok(())
                    })),
                )
                .ok()?;
        }
        Some(rx)
    }

    fn collect_cookies(list: ICoreWebView2CookieList) -> Option<String> {
        let mut values = Vec::new();
        let mut signed_in = false;
        let mut count = 0;
        unsafe {
            list.Count(&mut count).ok()?;
            for i in 0..count.min(256) {
                let cookie = list.GetValueAtIndex(i).ok()?;
                let mut field = PWSTR::null();
                cookie.Domain(&mut field).ok()?;
                if !matches!(
                    take_pwstr(field).trim_start_matches('.'),
                    "youtube.com" | "music.youtube.com"
                ) {
                    continue;
                }
                field = PWSTR::null();
                cookie.Name(&mut field).ok()?;
                let name = take_pwstr(field);
                if !matches!(
                    name.as_str(),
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
                ) {
                    continue;
                }
                field = PWSTR::null();
                cookie.Value(&mut field).ok()?;
                let value = take_pwstr(field);
                signed_in |= !value.is_empty()
                    && matches!(
                        name.as_str(),
                        "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID"
                    );
                values.push(format!("{name}={value}"));
            }
        }
        values.sort();
        signed_in.then(|| values.join("; "))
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
        && (matches!(url.host_str(), Some("www.google.com.br" | "www.google.com"))
            && url.path() == "/accounts/SetSID"
            || matches!(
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
            ))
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
            "https://www.google.com.br/accounts/SetSID",
            "https://accounts.youtube.com/accounts/SetSID",
        ] {
            assert!(destination(url).is_some());
        }
        for url in [
            "http://youtube.com",
            "https://www.google.com.br/search",
            "https://www.google.com.br.example.org/accounts/SetSID",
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
