//! Session established by the user's Lume WebView, never imported from another browser.
use crate::{
    error::SpotifyError,
    login::{read_private, write_private},
};
use serde::{Deserialize, Serialize};
use std::sync::{Arc, Mutex};

#[derive(Clone, Serialize, Deserialize)]
struct Stored {
    cookie: String,
}
#[derive(Clone, Default)]
pub struct WebSession {
    state: Arc<Mutex<(u64, Option<Stored>)>>,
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
            .and_then(|_| read_private::<Stored>(&path()).ok())
            .and_then(|(s, _)| validate(&s.cookie).then_some(s));
        Self {
            state: Arc::new(Mutex::new((0, stored))),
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
    pub fn update(&self, cookie: Option<String>) -> Result<bool, SpotifyError> {
        if cookie.as_ref().is_some_and(|c| !validate(c)) {
            return Err(invalid());
        }
        let mut state = self.state.lock().unwrap_or_else(|e| e.into_inner());
        if state.1.as_ref().map(|s| &s.cookie) == cookie.as_ref() {
            return Ok(false);
        }
        if let Some(cookie) = &cookie {
            write_private(
                &path(),
                &Stored {
                    cookie: cookie.clone(),
                },
            )?;
        } else {
            match std::fs::remove_file(path()) {
                Ok(()) => {}
                Err(e) if e.kind() == std::io::ErrorKind::NotFound => {}
                Err(e) => return Err(e.into()),
            }
        }
        state.0 = state.0.wrapping_add(1);
        state.1 = cookie.map(|cookie| Stored { cookie });
        Ok(true)
    }
    /// Standard web-client authorization; this is not used for media URLs or third-party requests.
    pub(crate) fn headers(&self, timestamp: u64) -> Option<(String, String)> {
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
        Some((cookie.clone(), auth.join(" ")))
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
                Some(Stored {
                    cookie: "SAPISID=synthetic".into(),
                }),
            ))),
        };
        let (cookie, auth) = session.headers(42).unwrap();
        assert_eq!(cookie, "SAPISID=synthetic");
        assert!(auth.starts_with("SAPISIDHASH 42_"));
        assert_ne!(auth, session.headers(43).unwrap().1);
        assert!(!auth.contains("synthetic"));
    }
}
