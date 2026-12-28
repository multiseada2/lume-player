//! YouTube Music InnerTube transport (`WEB_REMIX` for catalog and `VISIONOS` /
//! `IOS_PRODUCER` for unencrypted audio streams), ported from ytm-rs.

use crate::error::SpotifyError;
use crate::user_data;
use base64::Engine;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::path::PathBuf;
use std::sync::Arc;
use std::time::{Duration, SystemTime, UNIX_EPOCH};
use tokio::sync::Mutex;

pub const ORIGIN: &str = "https://music.youtube.com";
pub const WEB_UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36";
pub const VISIONOS_UA: &str = "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15";
pub const IOS_PRODUCER_UA: &str = "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";

const FALLBACK_VERSION: &str = "1.20261006.10.00";
const REFRESH_SECS: u64 = 24 * 3600;
const CONSENT: &str = "SOCS=CAISAiAD";

#[derive(Default, Clone, Serialize, Deserialize)]
struct WebState {
    version: String,
    visitor_data: String,
    at: u64,
}

#[derive(Clone)]
pub struct YtmClient {
    http: reqwest::Client,
    file: PathBuf,
    web: Arc<Mutex<Option<WebState>>>,
    pub session: super::session::WebSession,
}

pub struct YtmStream {
    pub url: String,
    pub size: u64,
    pub duration_ms: u64,
    pub itag: u32,
    pub bitrate: Option<u64>,
    pub user_agent: &'static str,
}

pub struct YtmHlsStream {
    pub segments: Vec<(f64, String)>,
    pub duration_ms: u64,
    pub user_agent: &'static str,
}

struct PlayerClient {
    name: &'static str,
    id: &'static str,
    version: &'static str,
    ua: &'static str,
    model: &'static str,
    os: &'static str,
    os_version: &'static str,
}

const VISIONOS: PlayerClient = PlayerClient {
    name: "VISIONOS",
    id: "101",
    version: "1.02",
    ua: VISIONOS_UA,
    model: "RealityDevice17,1",
    os: "visionOS",
    os_version: "26.5.23O471",
};

const IOS_PRODUCER: PlayerClient = PlayerClient {
    name: "IOS_PRODUCER",
    id: "92",
    version: "0.147.945",
    ua: IOS_PRODUCER_UA,
    model: "iPhone16,2",
    os: "iPhone",
    os_version: "18.3.2.22D82",
};

fn unix_secs() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0)
}

fn build_http() -> reqwest::Client {
    crate::proxy::client_builder()
        .connect_timeout(Duration::from_secs(12))
        .pool_idle_timeout(Duration::from_secs(45))
        .build()
        .unwrap_or_else(|_| reqwest::Client::new())
}

fn between<'a>(s: &'a str, start: &str, end: &str) -> Option<&'a str> {
    let i = s.find(start)? + start.len();
    let j = s[i..].find(end)?;
    Some(&s[i..i + j])
}

fn response_visitor(v: &Value) -> Option<&str> {
    v["responseContext"]["visitorData"]
        .as_str()
        .filter(|s| !s.is_empty())
}

fn locale_pair() -> (&'static str, &'static str) {
    match crate::client::language_code().as_deref() {
        Some("pt") => ("pt", "BR"),
        Some("es") => ("es", "ES"),
        Some("fr") => ("fr", "FR"),
        Some("de") => ("de", "DE"),
        Some("ru") => ("ru", "RU"),
        Some("pl") => ("pl", "PL"),
        Some("id") => ("id", "ID"),
        _ => ("en", "US"),
    }
}

fn ytm_err(msg: impl Into<String>) -> SpotifyError {
    SpotifyError::Io(std::io::Error::other(msg.into()))
}

impl Default for YtmClient {
    fn default() -> Self {
        Self::new()
    }
}

impl YtmClient {
    pub fn new() -> Self {
        let file = user_data::data_dir().join("ytmapi.json");
        let cached = std::fs::read(&file)
            .ok()
            .and_then(|b| serde_json::from_slice::<WebState>(&b).ok());
        Self {
            session: super::session::WebSession::load(),
            http: build_http(),
            file,
            web: Arc::new(Mutex::new(cached)),
        }
    }

    pub fn http(&self) -> &reqwest::Client {
        &self.http
    }

    async fn web(&self, fresh: bool) -> WebState {
        let mut slot = self.web.lock().await;
        let now = unix_secs();
        let stale = slot.as_ref().is_none_or(|w| {
            fresh || now.saturating_sub(w.at) > REFRESH_SECS || w.visitor_data.is_empty()
        });
        if stale {
            if let Ok(w) = self.read_web().await {
                if let Some(parent) = self.file.parent() {
                    let _ = std::fs::create_dir_all(parent);
                }
                if let Ok(bytes) = serde_json::to_vec(&w) {
                    let _ = std::fs::write(&self.file, bytes);
                }
                *slot = Some(w);
            }
        }
        slot.clone().unwrap_or_else(|| WebState {
            version: FALLBACK_VERSION.into(),
            ..Default::default()
        })
    }

    async fn read_web(&self) -> Result<WebState, SpotifyError> {
        let resp = self
            .http
            .get(ORIGIN)
            .header("User-Agent", WEB_UA)
            .header("Cookie", CONSENT)
            .header("Accept-Language", "en")
            .timeout(Duration::from_secs(15))
            .send()
            .await?
            .error_for_status()?;
        let cookie = resp.headers().get_all("set-cookie").iter().find_map(|c| {
            let v = c
                .to_str()
                .ok()?
                .strip_prefix("__Secure-YEC=")?
                .split(';')
                .next()?;
            (!v.is_empty()).then(|| v.to_owned())
        });
        let html = resp.text().await?;
        let visitor_data = cookie
            .or_else(|| between(&html, "\"VISITOR_DATA\":\"", "\"").map(str::to_owned))
            .ok_or_else(|| ytm_err("no visitor data on music.youtube.com"))?;
        let version = between(&html, "\"INNERTUBE_CLIENT_VERSION\":\"", "\"")
            .or_else(|| between(&html, "\"INNERTUBE_CONTEXT_CLIENT_VERSION\":\"", "\""))
            .unwrap_or(FALLBACK_VERSION)
            .to_owned();
        Ok(WebState {
            version,
            visitor_data,
            at: unix_secs(),
        })
    }

    pub async fn visitor_data(&self, fresh: bool) -> Result<String, SpotifyError> {
        let mut w = self.web(fresh).await;
        if w.visitor_data.is_empty() {
            if let Ok(v) = self
                .call("music/get_search_suggestions", json!({ "input": "" }))
                .await
            {
                if let Some(vis) = response_visitor(&v) {
                    w.visitor_data = vis.to_owned();
                }
            }
        }
        if w.visitor_data.is_empty() {
            return Err(ytm_err("could not obtain YouTube visitor ID"));
        }
        Ok(w.visitor_data)
    }

    async fn keep_visitor(&self, visitor: &str) {
        let mut slot = self.web.lock().await;
        if slot
            .as_ref()
            .is_some_and(|w| !w.visitor_data.is_empty())
        {
            return;
        }
        let version = slot
            .as_ref()
            .map(|w| w.version.clone())
            .filter(|v| !v.is_empty())
            .unwrap_or_else(|| FALLBACK_VERSION.into());
        let w = WebState {
            version,
            visitor_data: visitor.to_owned(),
            at: unix_secs(),
        };
        if let Ok(bytes) = serde_json::to_vec(&w) {
            let _ = std::fs::write(&self.file, bytes);
        }
        *slot = Some(w);
    }

    /// Calls a `WEB_REMIX` InnerTube endpoint anonymously with automatic retries.
    pub async fn call(&self, endpoint: &str, body: Value) -> Result<Value, SpotifyError> {
        match self.call_once(endpoint, &body, false).await {
            Ok(v) => Ok(v),
            Err(first) => {
                let retryable = matches!(
                    &first,
                    SpotifyError::Status { status, .. }
                        if matches!(*status, 400 | 403 | 429) || *status >= 500
                );
                if !retryable {
                    return Err(first);
                }
                let mut last = first;
                for (i, wait) in [450u64, 1400, 2600].into_iter().enumerate() {
                    let stale = matches!(&last, SpotifyError::Status { status: 400, .. });
                    let fresh = stale || i == 2;
                    tokio::time::sleep(Duration::from_millis(wait)).await;
                    match self.call_once(endpoint, &body, fresh).await {
                        Ok(v) => return Ok(v),
                        Err(e) => last = e,
                    }
                }
                Err(last)
            }
        }
    }

    async fn call_once(
        &self,
        endpoint: &str,
        body: &Value,
        fresh: bool,
    ) -> Result<Value, SpotifyError> {
        let web = self.web(fresh).await;
        let (hl, gl) = locale_pair();
        let mut payload = body.clone();
        payload["context"] = json!({
            "client": {
                "clientName": "WEB_REMIX",
                "clientVersion": web.version,
                "platform": "DESKTOP",
                "originalUrl": ORIGIN,
                "visitorData": web.visitor_data,
                "hl": hl,
                "gl": gl,
            },
            "request": { "useSsl": true },
            "user": { "lockedSafetyMode": false },
        });
        let mut req = self
            .http
            .post(format!("{ORIGIN}/youtubei/v1/{endpoint}?prettyPrint=false"))
            .header("User-Agent", WEB_UA)
            .header("Origin", ORIGIN)
            .header("X-Origin", ORIGIN)
            .header("Referer", ORIGIN)
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", &web.version)
            .timeout(Duration::from_secs(15));
        if let Some((account, authorization)) = self.session.headers(unix_secs()) {
            // Never mix anonymous bootstrap identity or duplicate Cookie headers with a signed-in request.
            payload["context"]["client"].as_object_mut().unwrap().remove("visitorData");
            req = req.header("Cookie", account.cookie).header("Authorization", authorization)
                .header("X-Goog-AuthUser", account.index.to_string()).header("X-Youtube-Bootstrap-Logged-In", "true");
            if let Some(channel) = account.channel {
                req = req.header("X-Goog-PageId", channel);
            }
        } else {
            req = req.header("Cookie", CONSENT);
            if !web.visitor_data.is_empty() {
                req = req.header("X-Goog-Visitor-Id", &web.visitor_data);
            }
        }
        let resp = req.json(&payload).send().await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(SpotifyError::Status {
                status: status.as_u16(),
                body: text.chars().take(240).collect(),
            });
        }
        let v: Value = serde_json::from_str(&text)?;
        if !self.session.connected() && web.visitor_data.is_empty() {
            if let Some(vis) = response_visitor(&v) {
                self.keep_visitor(vis).await;
            }
        }
        Ok(v)
    }

    /// Calls YouTube's `/player` endpoint as the visionOS client (unciphered direct URLs + HLS).
    pub async fn player_visionos(&self, video_id: &str) -> Result<Value, SpotifyError> {
        let visitor = self.visitor_data(false).await.unwrap_or_default();
        self.player_with(video_id, &visitor, &VISIONOS).await
    }

    /// Calls YouTube's `/player` endpoint as iOS Producer (fallback for Made for Kids tracks).
    pub async fn player_ios_producer(&self, video_id: &str) -> Result<Value, SpotifyError> {
        let visitor = self.visitor_data(false).await.unwrap_or_default();
        self.player_with(video_id, &visitor, &IOS_PRODUCER).await
    }

    async fn player_with(
        &self,
        video_id: &str,
        visitor_data: &str,
        client: &PlayerClient,
    ) -> Result<Value, SpotifyError> {
        let body = json!({
            "context": {
                "client": {
                    "clientName": client.name,
                    "clientVersion": client.version,
                    "deviceMake": "Apple",
                    "deviceModel": client.model,
                    "userAgent": client.ua,
                    "osName": client.os,
                    "osVersion": client.os_version,
                    "hl": "en",
                    "gl": "US",
                    "visitorData": visitor_data,
                }
            },
            "videoId": video_id,
            "contentCheckOk": true,
            "racyCheckOk": true,
        });
        let resp = self
            .http
            .post("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            .header("User-Agent", client.ua)
            .header("X-YouTube-Client-Name", client.id)
            .header("X-YouTube-Client-Version", client.version)
            .header("X-Goog-Visitor-Id", visitor_data)
            .header("Origin", "https://www.youtube.com")
            .timeout(Duration::from_secs(10))
            .json(&body)
            .send()
            .await?;
        let status = resp.status();
        let text = resp.text().await?;
        if !status.is_success() {
            return Err(SpotifyError::Status {
                status: status.as_u16(),
                body: text.chars().take(240).collect(),
            });
        }
        let v: Value = serde_json::from_str(&text)?;
        let playability = &v["playabilityStatus"];
        if playability["status"] != "OK" {
            let code = playability["status"].as_str().unwrap_or("UNPLAYABLE");
            let reason = playability["reason"]
                .as_str()
                .unwrap_or("track cannot be played");
            return Err(ytm_err(format!("{code}: {reason}")));
        }
        Ok(v)
    }

    /// Resolves an AAC progressive stream (itag 140 / 139) from a `/player` response.
    pub fn pick_aac_stream(resp: &Value, ua: &'static str) -> Option<YtmStream> {
        let formats = resp["streamingData"]["adaptiveFormats"]
            .as_array()
            .map(Vec::as_slice)
            .unwrap_or_default();
        for itag in [140u64, 139] {
            let Some(f) = audio_format(formats, itag) else {
                continue;
            };
            let Some(url) = f["url"].as_str() else {
                continue;
            };
            let size = f["contentLength"]
                .as_str()
                .and_then(|s| s.parse::<u64>().ok())
                .unwrap_or(0);
            let duration_ms = f["approxDurationMs"]
                .as_str()
                .and_then(|s| s.parse::<u64>().ok())
                .unwrap_or(0);
            let bitrate = f["averageBitrate"]
                .as_u64()
                .or_else(|| f["bitrate"].as_u64())
                .filter(|&b| b > 0);
            return Some(YtmStream {
                url: url.to_owned(),
                size,
                duration_ms,
                itag: itag as u32,
                bitrate,
                user_agent: ua,
            });
        }
        None
    }

    /// Resolves HLS audio segments (itag 234, AAC-LC ADTS) from a visionOS `/player` response.
    pub async fn resolve_hls_audio(&self, resp: &Value) -> Result<YtmHlsStream, SpotifyError> {
        let master_url = resp["streamingData"]["hlsManifestUrl"]
            .as_str()
            .ok_or_else(|| ytm_err("no HLS manifest in visionOS player response"))?;
        let formats = resp["streamingData"]["adaptiveFormats"]
            .as_array()
            .map(Vec::as_slice)
            .unwrap_or_default();
        let aac = audio_format(formats, 140);
        let track = aac.and_then(|f| f["audioTrack"]["id"].as_str());
        let master = self
            .http
            .get(master_url)
            .header("User-Agent", VISIONOS_UA)
            .timeout(Duration::from_secs(10))
            .send()
            .await?
            .error_for_status()?
            .text()
            .await?;
        let media_url = hls_audio_playlist(&master, "234", track)
            .ok_or_else(|| ytm_err("no AAC audio (234) in HLS manifest"))?;
        let media = self
            .http
            .get(&media_url)
            .header("User-Agent", VISIONOS_UA)
            .timeout(Duration::from_secs(10))
            .send()
            .await?
            .error_for_status()?
            .text()
            .await?;
        let (segments, listed_secs) = hls_segments(&media);
        if segments.is_empty() {
            return Err(ytm_err("empty HLS audio playlist"));
        }
        let duration_ms = aac
            .and_then(|f| f["approxDurationMs"].as_str()?.parse().ok())
            .unwrap_or((listed_secs * 1000.0) as u64);
        Ok(YtmHlsStream {
            segments,
            duration_ms,
            user_agent: VISIONOS_UA,
        })
    }
}

fn audio_format(formats: &[Value], itag: u64) -> Option<&Value> {
    let same = || formats.iter().filter(move |f| f["itag"] == itag);
    same()
        .find(|f| f["xtags"].as_str().is_some_and(is_original))
        .or_else(|| same().find(|f| f["audioTrack"]["audioIsDefault"] == true))
        .or_else(|| same().next())
}

fn is_original(xtags: &str) -> bool {
    const PAIR: &[u8] = b"\x05acont\x12\x08original";
    base64::engine::general_purpose::URL_SAFE_NO_PAD
        .decode(xtags.trim_end_matches('='))
        .is_ok_and(|b| b.windows(PAIR.len()).any(|w| w == PAIR))
}

fn hls_audio_playlist(master: &str, group: &str, track: Option<&str>) -> Option<String> {
    let group_tag = format!("GROUP-ID=\"{group}\"");
    let renditions = || {
        master.lines().filter(|l| {
            l.starts_with("#EXT-X-MEDIA:")
                && l.contains("TYPE=AUDIO")
                && l.contains(&group_tag)
                && l.contains("URI=\"")
        })
    };
    let wanted = track.map(|t| format!("YT-EXT-AUDIO-CONTENT-ID=\"{t}\""));
    let line = wanted
        .and_then(|w| renditions().find(|l| l.contains(&w)))
        .or_else(|| renditions().next())?;
    let uri = &line[line.find("URI=\"")? + 5..];
    Some(uri[..uri.find('"')?].to_owned())
}

fn hls_segments(media: &str) -> (Vec<(f64, String)>, f64) {
    let (mut out, mut at, mut dur) = (Vec::new(), 0.0, 0.0);
    for line in media.lines().map(str::trim) {
        if let Some(d) = line.strip_prefix("#EXTINF:") {
            dur = d
                .split(',')
                .next()
                .and_then(|d| d.trim().parse().ok())
                .unwrap_or(0.0);
        } else if !line.is_empty() && !line.starts_with('#') {
            out.push((at, line.to_owned()));
            at += dur;
            dur = 0.0;
        }
    }
    (out, at)
}
