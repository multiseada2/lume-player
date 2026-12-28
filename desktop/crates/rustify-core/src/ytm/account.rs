//! Desktop Google sign-in and read-only playlist access through YouTube Data API v3.

use crate::{
    catalog::{ImageSet, ImageSource, LibraryItem, LibraryKind, LibraryV3, PlaylistPage, Track},
    error::SpotifyError,
    login::{read_private, write_private},
};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use reqwest::{Client, Url};
use ring::{
    digest,
    rand::{SecureRandom, SystemRandom},
};
use serde::{Deserialize, Serialize};
use serde_json::Value;
use std::{
    io,
    path::PathBuf,
    sync::{Arc, RwLock},
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tokio::{
    io::{AsyncReadExt, AsyncWriteExt},
    net::TcpListener,
    sync::Mutex,
    time::timeout,
};

const API: &str = "https://www.googleapis.com/youtube/v3";
const TOKEN: &str = "https://oauth2.googleapis.com/token";
const SCOPE: &str = "https://www.googleapis.com/auth/youtube.readonly";
const CALLBACK: &str = "/oauth/youtube";

fn error(message: &'static str) -> SpotifyError {
    SpotifyError::Io(io::Error::other(message))
}

#[derive(Clone, Deserialize, Serialize)]
struct DesktopClient {
    client_id: String,
    client_secret: String,
}

#[derive(Deserialize, Serialize)]
struct OAuthFile {
    installed: DesktopClient,
}

fn imported_config_path() -> PathBuf {
    crate::user_data::data_dir().join("youtube_oauth_imported.json")
}

fn valid_client(file: OAuthFile) -> Option<DesktopClient> {
    let client = file.installed;
    let id = client
        .client_id
        .strip_suffix(".apps.googleusercontent.com")?;
    (!id.is_empty()
        && id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-')
        && !client.client_secret.is_empty()
        && client
            .client_secret
            .bytes()
            .all(|byte| byte.is_ascii_graphic()))
    .then_some(client)
}

fn client_config() -> Option<DesktopClient> {
    let local = crate::user_data::data_dir().join("youtube_oauth.json");
    let parse = |json: &str| {
        serde_json::from_str::<OAuthFile>(json)
            .ok()
            .and_then(valid_client)
    };
    read_private::<OAuthFile>(&imported_config_path())
        .ok()
        .and_then(|(file, _)| valid_client(file))
        .or_else(|| {
            let path = std::env::var_os("LUME_GOOGLE_OAUTH_FILE")
                .map(PathBuf::from)
                .unwrap_or(local);
            std::fs::read_to_string(path)
                .ok()
                .and_then(|json| parse(&json))
        })
        .or_else(|| {
            std::env::var("LUME_GOOGLE_OAUTH_JSON")
                .ok()
                .and_then(|json| parse(&json))
        })
        .or_else(|| option_env!("LUME_GOOGLE_OAUTH_JSON").and_then(parse))
}

fn session_path() -> PathBuf {
    crate::user_data::data_dir().join("youtube_session.json")
}

fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs()
}

#[derive(Serialize, Deserialize)]
struct Session {
    #[serde(default)]
    channel_name: String,
    client_id: String,
    access_token: String,
    refresh_token: String,
    expires_at: u64,
}

#[derive(Deserialize)]
struct TokenReply {
    access_token: String,
    refresh_token: Option<String>,
    expires_in: u64,
}

#[derive(Clone)]
pub struct Account {
    client: Arc<RwLock<Option<DesktopClient>>>,
    http: Client,
    session: Arc<Mutex<Option<Session>>>,
    initially_connected: bool,
}

impl Default for Account {
    fn default() -> Self {
        let client = client_config();
        let session = client.as_ref().and_then(|client| {
            let (session, _): (Session, _) = read_private(&session_path()).ok()?;
            (session.client_id == client.client_id && !session.refresh_token.is_empty())
                .then_some(session)
        });
        Self {
            client: Arc::new(RwLock::new(client)),
            http: Client::builder()
                .timeout(Duration::from_secs(15))
                .build()
                .unwrap_or_default(),
            initially_connected: session.is_some(),
            session: Arc::new(Mutex::new(session)),
        }
    }
}

impl Account {
    pub fn configured(&self) -> bool {
        self.client.read().is_ok_and(|client| client.is_some())
    }

    pub fn initially_connected(&self) -> bool {
        self.initially_connected
    }

    pub fn channel_name(&self) -> Option<String> {
        let current = self.session.try_lock().ok()?;
        let name = current.as_ref()?.channel_name.trim();
        (!name.is_empty()).then(|| name.to_owned())
    }

    pub fn session_is_absent(&self) -> bool {
        self.session
            .try_lock()
            .is_ok_and(|session| session.is_none())
    }

    pub async fn import_config(&self, path: &std::path::Path) -> Result<(), SpotifyError> {
        use std::io::Read;
        let mut json = Vec::new();
        std::fs::File::open(path)?
            .take(65_537)
            .read_to_end(&mut json)?;
        let invalid = || error("Choose a valid Google Desktop OAuth JSON file.");
        if json.len() > 65_536 {
            return Err(invalid());
        }
        let client = valid_client(serde_json::from_slice(&json).map_err(|_| invalid())?)
            .ok_or_else(invalid)?;
        let session = self.session.lock().await;
        if session.is_some() {
            return Err(error(
                "Disconnect YouTube Music before changing OAuth configuration.",
            ));
        }
        let mut current = self
            .client
            .write()
            .map_err(|_| error("Could not update OAuth configuration."))?;
        write_private(
            &imported_config_path(),
            &OAuthFile {
                installed: client.clone(),
            },
        )?;
        *current = Some(client);
        Ok(())
    }

    pub async fn sign_in(&self, open: impl FnOnce(String)) -> Result<(), SpotifyError> {
        let client = self
            .client
            .read()
            .ok()
            .and_then(|client| client.clone())
            .ok_or_else(|| error("YouTube sign-in is not configured."))?;
        let listener = TcpListener::bind(("127.0.0.1", 0)).await?;
        let redirect = format!(
            "http://127.0.0.1:{}{CALLBACK}",
            listener.local_addr()?.port()
        );
        let rng = SystemRandom::new();
        let random = || -> Result<String, SpotifyError> {
            let mut bytes = [0u8; 32];
            rng.fill(&mut bytes)
                .map_err(|_| error("Could not start YouTube sign-in."))?;
            Ok(URL_SAFE_NO_PAD.encode(bytes))
        };
        let state = random()?;
        let verifier = random()?;
        let challenge =
            URL_SAFE_NO_PAD.encode(digest::digest(&digest::SHA256, verifier.as_bytes()));
        let url = Url::parse_with_params(
            "https://accounts.google.com/o/oauth2/v2/auth",
            [
                ("client_id", client.client_id.as_str()),
                ("redirect_uri", redirect.as_str()),
                ("response_type", "code"),
                ("scope", SCOPE),
                ("access_type", "offline"),
                ("prompt", "select_account consent"),
                ("state", state.as_str()),
                ("code_challenge", challenge.as_str()),
                ("code_challenge_method", "S256"),
            ],
        )
        .map_err(|_| error("Could not start YouTube sign-in."))?;
        open(url.to_string());
        let code = timeout(Duration::from_secs(180), receive_code(listener, &state))
            .await
            .map_err(|_| error("YouTube sign-in timed out."))??;
        let reply = self
            .exchange(
                &client,
                &[
                    ("code", &code),
                    ("code_verifier", &verifier),
                    ("redirect_uri", &redirect),
                    ("grant_type", "authorization_code"),
                ],
            )
            .await?;
        // Confirm that the granted scope can access YouTube before persisting a login.
        let channels = self
            .pages(
                "channels",
                &[("mine", "true"), ("part", "snippet")],
                &reply.access_token,
            )
            .await?;
        let channel_name = channels
            .first()
            .and_then(|channel| channel["snippet"]["title"].as_str())
            .unwrap_or_default()
            .to_owned();
        let session = Session {
            channel_name,
            client_id: client.client_id.clone(),
            access_token: reply.access_token,
            refresh_token: reply
                .refresh_token
                .filter(|token| !token.is_empty())
                .ok_or_else(|| error("Google did not return a YouTube refresh token."))?,
            expires_at: now().saturating_add(reply.expires_in),
        };
        let mut current = self.session.lock().await;
        write_private(&session_path(), &session)?;
        *current = Some(session);
        Ok(())
    }

    pub async fn sign_out(&self) -> Result<(), SpotifyError> {
        let mut session = self.session.lock().await;
        if let Some(current) = session.as_ref() {
            let response = self
                .http
                .post("https://oauth2.googleapis.com/revoke")
                .form(&[("token", &current.refresh_token)])
                .send()
                .await?;
            if !response.status().is_success()
                && response.status() != reqwest::StatusCode::BAD_REQUEST
            {
                return Err(error("Google could not revoke the YouTube session."));
            }
        }
        match std::fs::remove_file(session_path()) {
            Ok(()) => {}
            Err(e) if e.kind() == io::ErrorKind::NotFound => {}
            Err(e) => return Err(e.into()),
        }
        *session = None;
        Ok(())
    }

    async fn exchange(
        &self,
        client: &DesktopClient,
        params: &[(&str, &str)],
    ) -> Result<TokenReply, SpotifyError> {
        let mut form = vec![
            ("client_id", client.client_id.as_str()),
            ("client_secret", client.client_secret.as_str()),
        ];
        form.extend_from_slice(params);
        let response = self.http.post(TOKEN).form(&form).send().await?;
        if !response.status().is_success() {
            if response.status() == reqwest::StatusCode::BAD_REQUEST
                && response
                    .json::<Value>()
                    .await
                    .ok()
                    .and_then(|body| body["error"].as_str().map(str::to_owned))
                    .as_deref()
                    == Some("invalid_grant")
            {
                return Err(SpotifyError::MissingToken);
            }
            return Err(error("Google rejected YouTube sign-in."));
        }
        let reply: TokenReply = response.json().await?;
        if reply.access_token.is_empty() {
            return Err(error("Google did not return a YouTube access token."));
        }
        Ok(reply)
    }

    async fn access_token(&self) -> Result<Option<String>, SpotifyError> {
        let mut stored = self.session.lock().await;
        let client = self.client.read().ok().and_then(|client| client.clone());
        let (Some(client), Some(session)) = (client, stored.as_mut()) else {
            return Ok(None);
        };
        if session.expires_at <= now().saturating_add(45) {
            let result = self
                .exchange(
                    &client,
                    &[
                        ("grant_type", "refresh_token"),
                        ("refresh_token", &session.refresh_token),
                    ],
                )
                .await;
            let reply = match result {
                Ok(reply) => reply,
                Err(SpotifyError::MissingToken) => {
                    match std::fs::remove_file(session_path()) {
                        Ok(()) => {}
                        Err(err) if err.kind() == io::ErrorKind::NotFound => {}
                        Err(err) => return Err(err.into()),
                    }
                    *stored = None;
                    return Ok(None);
                }
                Err(err) => return Err(err),
            };
            session.access_token = reply.access_token;
            session.expires_at = now().saturating_add(reply.expires_in);
            if let Some(refresh) = reply.refresh_token.filter(|token| !token.is_empty()) {
                session.refresh_token = refresh;
            }
            write_private(&session_path(), session)?;
        }
        Ok(Some(session.access_token.clone()))
    }

    pub async fn library(&self) -> Result<LibraryV3, SpotifyError> {
        let Some(token) = self.access_token().await? else {
            return Ok(LibraryV3::default());
        };
        let lists = self
            .pages(
                "playlists",
                &[("mine", "true"), ("part", "snippet,contentDetails")],
                &token,
            )
            .await?;
        let items: Vec<_> = lists.iter().filter_map(library_item).collect();
        Ok(LibraryV3 {
            total_count: items.len() as u64,
            items,
        })
    }

    pub async fn playlist(&self, uri: &str) -> Result<Option<PlaylistPage>, SpotifyError> {
        let Some(token) = self.access_token().await? else {
            return Ok(None);
        };
        let id = super::ytm_id(uri).ok_or_else(|| error("Invalid YouTube playlist."))?;
        let lists = self
            .pages(
                "playlists",
                &[("id", id), ("part", "snippet,contentDetails")],
                &token,
            )
            .await?;
        let Some(list) = lists.first() else {
            return Ok(None);
        };
        let entries = self
            .pages(
                "playlistItems",
                &[("playlistId", id), ("part", "snippet,contentDetails")],
                &token,
            )
            .await?;
        let snippet = &list["snippet"];
        let tracks: Vec<_> = entries.iter().filter_map(playlist_track).collect();
        Ok(Some(PlaylistPage {
            uri: uri.into(),
            title: string(&snippet["title"]),
            description: string(&snippet["description"]),
            owner: string(&snippet["channelTitle"]),
            art: thumbnails(&snippet["thumbnails"]),
            total_tracks: tracks.len() as u64,
            tracks,
            ..Default::default()
        }))
    }

    async fn pages(
        &self,
        resource: &str,
        params: &[(&str, &str)],
        token: &str,
    ) -> Result<Vec<Value>, SpotifyError> {
        let mut items = Vec::new();
        let mut page = String::new();
        loop {
            let mut request = self
                .http
                .get(format!("{API}/{resource}"))
                .bearer_auth(token)
                .query(params)
                .query(&[("maxResults", "50")]);
            if !page.is_empty() {
                request = request.query(&[("pageToken", page.as_str())]);
            }
            let response: Value = request.send().await?.error_for_status()?.json().await?;
            if let Some(next) = response["items"].as_array() {
                items.extend(next.iter().cloned());
            }
            let next = response["nextPageToken"].as_str().unwrap_or_default();
            if next.is_empty() || next == page {
                return Ok(items);
            }
            page = next.into();
        }
    }
}

async fn receive_code(listener: TcpListener, state: &str) -> Result<String, SpotifyError> {
    loop {
        let (mut stream, _) = listener.accept().await?;
        let mut line = Vec::with_capacity(256);
        let read = timeout(Duration::from_secs(2), async {
            while line.len() < 4096 {
                let byte = stream.read_u8().await?;
                if byte == b'\n' {
                    break;
                }
                line.push(byte);
            }
            Ok::<_, io::Error>(())
        })
        .await;
        let target = match read {
            Ok(Ok(())) => std::str::from_utf8(&line)
                .ok()
                .and_then(|first| first.strip_prefix("GET "))
                .and_then(|first| first.split_ascii_whitespace().next()),
            _ => None,
        };
        let result = target.and_then(|target| callback(target, state));
        let (status, text) = match &result {
            Some(Ok(_)) => ("200 OK", "YouTube connected. Return to Lume."),
            Some(Err(_)) => (
                "400 Bad Request",
                "YouTube sign-in was canceled. Return to Lume.",
            ),
            None => ("404 Not Found", "No active sign-in at this address."),
        };
        let response = format!(
            "HTTP/1.1 {status}\r\nContent-Type: text/plain; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\nContent-Length: {}\r\n\r\n{text}",
            text.len()
        );
        let _ = timeout(
            Duration::from_secs(1),
            stream.write_all(response.as_bytes()),
        )
        .await;
        if let Some(result) = result {
            return result;
        }
    }
}

fn callback(target: &str, expected: &str) -> Option<Result<String, SpotifyError>> {
    let query = target.strip_prefix(CALLBACK)?.strip_prefix('?')?;
    let url = Url::parse(&format!("http://127.0.0.1{CALLBACK}?{query}")).ok()?;
    let params = url
        .query_pairs()
        .collect::<std::collections::HashMap<_, _>>();
    if params.get("state")?.as_ref() != expected {
        return None;
    }
    Some(
        params
            .get("code")
            .filter(|code| !code.is_empty())
            .map(|code| code.to_string())
            .ok_or_else(|| error("YouTube sign-in was canceled.")),
    )
}

fn string(value: &Value) -> String {
    value.as_str().unwrap_or_default().to_string()
}

fn thumbnails(value: &Value) -> ImageSet {
    let sources = value
        .as_object()
        .into_iter()
        .flat_map(|images| images.values())
        .filter_map(|image| {
            let url = image["url"].as_str()?;
            let host = Url::parse(url).ok()?;
            (host.scheme() == "https"
                && matches!(
                    host.host_str(),
                    Some("i.ytimg.com" | "lh3.googleusercontent.com")
                ))
            .then(|| ImageSource {
                url: url.to_owned(),
                width: image["width"].as_u64().and_then(|w| w.try_into().ok()),
                height: image["height"].as_u64().and_then(|h| h.try_into().ok()),
            })
        })
        .collect();
    ImageSet { sources }
}

fn library_item(item: &Value) -> Option<LibraryItem> {
    let id = item["id"].as_str().filter(|id| !id.is_empty())?;
    let snippet = &item["snippet"];
    Some(LibraryItem {
        uri: super::playlist_uri(id),
        kind: LibraryKind::Playlist,
        name: string(&snippet["title"]),
        subtitle: string(&snippet["channelTitle"]),
        art: thumbnails(&snippet["thumbnails"]),
        count: item["contentDetails"]["itemCount"].as_u64(),
        ..Default::default()
    })
}

fn playlist_track(item: &Value) -> Option<Track> {
    let id = item["contentDetails"]["videoId"]
        .as_str()
        .or_else(|| item["snippet"]["resourceId"]["videoId"].as_str())?;
    if id.len() != 11
        || !id
            .bytes()
            .all(|c| c.is_ascii_alphanumeric() || matches!(c, b'-' | b'_'))
    {
        return None;
    }
    let snippet = &item["snippet"];
    let title = snippet["title"].as_str()?;
    if matches!(title, "Private video" | "Deleted video") {
        return None;
    }
    Some(Track {
        uri: super::track_uri(id),
        title: title.to_owned(),
        artist_names: string(&snippet["videoOwnerChannelTitle"]),
        art: thumbnails(&snippet["thumbnails"]),
        playable: true,
        ..Default::default()
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn loopback_requires_exact_path_and_state() {
        assert!(callback("/oauth/youtube?state=wrong&code=123", "correct").is_none());
        assert!(callback("/favicon.ico?state=correct&code=123", "correct").is_none());
        assert!(callback(
            "/oauth/youtube?state=correct&error=access_denied",
            "correct"
        )
        .unwrap()
        .is_err());
        assert_eq!(
            callback("/oauth/youtube?state=correct&code=a%2Fb", "correct")
                .unwrap()
                .unwrap(),
            "a/b"
        );
    }

    #[test]
    fn maps_private_playlist_metadata_without_publishing_its_id() {
        let item = library_item(&json!({"id":"PRIVATE123","snippet":{"title":"My list"},"contentDetails":{"itemCount":2}})).unwrap();
        assert_eq!(item.uri, "ytm:playlist:PRIVATE123");
        assert_eq!(item.count, Some(2));
        let track = playlist_track(&json!({"snippet":{"title":"Example","videoOwnerChannelTitle":"Artist","resourceId":{"videoId":"Example_123"}}})).unwrap();
        assert_eq!(track.uri, "ytm:track:Example_123");
        assert!(playlist_track(
            &json!({"snippet":{"title":"Deleted video","resourceId":{"videoId":"Example_123"}}})
        )
        .is_none());
    }
}
