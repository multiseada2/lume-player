//! Session established by the user's Lume WebView, never imported from another browser.
use crate::{
    error::SpotifyError,
    login::{read_private, write_private},
};
use serde::{Deserialize, Serialize};
use std::sync::{Arc, Mutex};

#[derive(Clone, Serialize, Deserialize, PartialEq)]
pub struct WebAccount {
    pub cookie: String,
    #[serde(default)]
    pub index: u8,
    #[serde(default)]
    pub channel: Option<String>,
}
impl WebAccount {
    fn valid(&self) -> bool {
        validate(&self.cookie)
            && self.index < 100
            && self.channel.as_deref().is_none_or(|id| {
                (1..=32).contains(&id.len()) && id.bytes().all(|c| c.is_ascii_digit())
            })
    }
    fn identity(&self) -> (u8, Option<&str>, Option<&str>) {
        let sid = self
            .cookie
            .split(';')
            .filter_map(|p| p.trim().split_once('='))
            .find(|(k, _)| matches!(*k, "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID"))
            .map(|(_, v)| v);
        (self.index, self.channel.as_deref(), sid)
    }
}
#[derive(Clone, Default)]
pub struct WebSession {
    state: Arc<Mutex<(u64, Option<WebAccount>)>>,
}
fn path() -> std::path::PathBuf {
    crate::user_data::data_dir().join("youtube_web_session.json")
}
fn invalid() -> SpotifyError {
    std::io::Error::other("Invalid YouTube web session").into()
}
fn validate(cookie: &str) -> bool {
    cookie.len() <= 32768
        && !cookie.is_empty()
        && cookie.bytes().all(|b| (32..127).contains(&b))
        && cookie.split(';').any(|p| {
            p.trim().split_once('=').is_some_and(|(k, v)| {
                matches!(k, "SAPISID" | "__Secure-1PAPISID" | "__Secure-3PAPISID") && !v.is_empty()
            })
        })
}
impl WebSession {
    pub fn load() -> Self {
        let stored = std::fs::metadata(path())
            .ok()
            .filter(|m| m.len() <= 65536)
            .and_then(|_| read_private::<WebAccount>(&path()).ok())
            .and_then(|(s, legacy)| {
                if !s.valid() { return None; }
                if legacy {
                    // Upgrade legacy plaintext using the OS-backed store.
                    write_private(&path(), &s).ok()?;
                }
                Some(s)
            });
        Self {
            state: Arc::new(Mutex::new((0, stored))),
        }
    }
    pub fn account_for_channel(&self, channel: Option<String>) -> Option<WebAccount> {
        let mut account = self
            .state
            .lock()
            .unwrap_or_else(|e| e.into_inner())
            .1
            .clone()?;
        account.channel = channel;
        account.valid().then_some(account)
    }

    pub fn selected_channel(&self) -> Option<String> {
        self.state
            .lock()
            .unwrap_or_else(|e| e.into_inner())
            .1
            .as_ref()?
            .channel
            .clone()
    }

    /// Used for validation before a channel becomes the saved account identity.
    pub(crate) fn temporary(account: WebAccount) -> Self {
        Self {
            state: Arc::new(Mutex::new((0, Some(account)))),
        }
    }

    pub fn generation(&self) -> u64 {
        self.state.lock().unwrap_or_else(|e| e.into_inner()).0
    }
    pub fn connected(&self) -> bool {
        self.state
            .lock()
            .unwrap_or_else(|e| e.into_inner())
            .1
            .is_some()
    }
    pub fn update(&self, cookie: Option<WebAccount>) -> Result<bool, SpotifyError> {
        if cookie.as_ref().is_some_and(|c| !c.valid()) {
            return Err(invalid());
        }
        let mut state = self.state.lock().unwrap_or_else(|e| e.into_inner());
        if cookie.is_some() && state.1 == cookie {
            return Ok(false);
        }
        let changed =
            state.1.as_ref().map(WebAccount::identity) != cookie.as_ref().map(WebAccount::identity);
        if let Some(account) = &cookie {
            write_private(&path(), account)?;
        } else {
            match std::fs::remove_file(path()) {
                Ok(()) => {}
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
                Err(e) => return Err(e.into()),
            }
        }
        if changed {
            state.0 = state.0.wrapping_add(1);
        }
        state.1 = cookie;
        Ok(changed)
    }
    /// Standard web-client authorization; this is not used for media URLs or third-party requests.
    pub(crate) fn headers(&self, timestamp: u64) -> Option<(WebAccount, String)> {
        let state = self.state.lock().unwrap_or_else(|e| e.into_inner());
        let cookie = &state.1.as_ref()?.cookie;
        let values: Vec<_> = cookie
            .split(';')
            .filter_map(|p| p.trim().split_once('='))
            .collect();
        let mut auth = Vec::new();
        for (key, scheme) in [
            ("SAPISID", "SAPISIDHASH"),
            ("__Secure-1PAPISID", "SAPISID1PHASH"),
            ("__Secure-3PAPISID", "SAPISID3PHASH"),
        ] {
            if let Some((_, value)) = values.iter().find(|(k, _)| *k == key) {
                let input = format!("{timestamp} {value} {}", super::api::ORIGIN);
                let hash =
                    ring::digest::digest(&ring::digest::SHA1_FOR_LEGACY_USE_ONLY, input.as_bytes());
                let hex: String = hash.as_ref().iter().map(|b| format!("{b:02x}")).collect();
                auth.push(format!("{scheme} {timestamp}_{hex}"));
            }
        }
        Some((state.1.as_ref()?.clone(), auth.join(" ")))
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rejects_headers_and_oversized_input() {
        assert!(!validate("SAPISID=synthetic\r\nX-Test: injected"));
        assert!(!validate(&format!("SAPISID={}", "x".repeat(32768))));
        assert!(!validate("VISITOR_INFO1_LIVE=visitor"));
        assert!(validate("SAPISID=synthetic; SID=synthetic"));
    }
    #[test]
    fn authorization_uses_fixed_origin_and_timestamp() {
        let session = WebSession {
            state: Arc::new(Mutex::new((
                1,
                Some(WebAccount {
                    cookie: "SAPISID=synthetic".into(),
                    index: 2,
                    channel: Some("123456".into()),
                }),
            ))),
        };
        let (cookie, auth) = session.headers(42).unwrap();
        assert_eq!(cookie.cookie, "SAPISID=synthetic");
        assert_eq!(cookie.index, 2);
        let mut rotated = cookie.clone();
        rotated.cookie.push_str("; SIDCC=new");
        assert_eq!(cookie.identity(), rotated.identity());
        rotated.channel = None;
        assert_ne!(cookie.identity(), rotated.identity());
        rotated.channel = Some("123\r\n".into());
        assert!(!rotated.valid());
        assert!(auth.starts_with("SAPISIDHASH 42_"));
        assert_ne!(auth, session.headers(43).unwrap().1);
        assert!(!auth.contains("synthetic"));
    }
}
