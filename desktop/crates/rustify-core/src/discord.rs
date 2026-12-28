//! Discord Rich Presence (raw IPC over `\\.\pipe\discord-ipc-N` on Windows,
//! Unix domain sockets on Linux/macOS).
//!
//! Lume uses its own registered Discord application ID, set in Settings or
//! through `LUME_DISCORD_CLIENT_ID`.

use crate::{catalog::Track, user_data::data_dir};
use serde_json::{json, Value};
use std::fs;
use std::sync::mpsc::{self, Receiver, Sender};
use std::sync::{
    atomic::{AtomicU8, Ordering},
    Arc,
};
use std::thread;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct DiscordActivity {
    pub details: String,
    pub state: String,
    pub start_timestamp: Option<u64>,
    pub end_timestamp: Option<u64>,
    cover: Option<String>,
    link: Option<String>,
    source: Option<Source>,
}

impl DiscordActivity {
    pub fn now(details: impl Into<String>, state: impl Into<String>) -> Self {
        Self {
            details: details.into(),
            state: state.into(),
            start_timestamp: Some(
                SystemTime::now()
                    .duration_since(UNIX_EPOCH)
                    .map(|d| d.as_secs())
                    .unwrap_or(0),
            ),
            ..Self::default()
        }
    }

    /// Builds an activity for a track/position; the timer is adjusted by the
    /// current playback position so Discord shows the right elapsed time.
    pub fn for_track(track: &Track, position_ms: u64, duration_ms: u64) -> Self {
        let now = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .map(|d| d.as_secs())
            .unwrap_or(0);
        let start = now.saturating_sub(position_ms / 1000);
        let end_timestamp = (duration_ms > position_ms)
            .then(|| start.saturating_add(duration_ms / 1000));
        let public = public_track(&track.uri);
        let cover = public.and_then(|(source, id, _)| {
            track.art.pick(512).filter(|url| source.allows_cover(url)).or_else(|| {
                matches!(source, Source::YouTube)
                    .then(|| format!("https://i.ytimg.com/vi/{id}/hqdefault.jpg"))
            })
        });
        Self {
            details: public.map(|(source, _, _)| format!("{} · {}", source.badge().0, track.title)).unwrap_or_else(|| track.title.clone()),
            state: track.artist_names.trim().to_owned(),
            start_timestamp: Some(start),
            end_timestamp,
            cover,
            link: public.map(|(source, id, kind)| match source {
                Source::Spotify => format!("https://open.spotify.com/{kind}/{id}"),
                Source::YouTube => format!("https://music.youtube.com/watch?v={id}"),
            }),
            source: public.map(|(source, _, _)| source),
        }
    }

    pub fn paused(mut self) -> Self {
        self.start_timestamp = None;
        self.end_timestamp = None;
        self.state = if self.state.is_empty() {
            "⏸".into()
        } else {
            format!("⏸ {}", self.state)
        };
        self
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
enum Source {
    Spotify,
    YouTube,
}

impl Source {
    fn badge(self) -> (&'static str, &'static str) {
        match self {
            Self::Spotify => ("Spotify", "https://www.google.com/s2/favicons?domain=spotify.com&sz=64"),
            Self::YouTube => ("YouTube Music", "https://www.gstatic.com/youtube/img/branding/favicon/favicon_48x48.png"),
        }
    }

    fn allows_cover(self, url: &str) -> bool {
        if url.len() > 512 {
            return false;
        }
        match self {
            Self::Spotify => url.strip_prefix("https://i.scdn.co/image/").is_some_and(|id| {
                !id.is_empty() && id.bytes().all(|c| c.is_ascii_alphanumeric())
            }),
            Self::YouTube => [
                "https://lh3.googleusercontent.com/",
                "https://yt3.googleusercontent.com/",
                "https://i.ytimg.com/",
            ]
            .iter()
            .any(|prefix| url.strip_prefix(prefix).is_some_and(|path| {
                !path.is_empty() && path.bytes().all(|c| {
                    c.is_ascii_alphanumeric() || b"_-./=%".contains(&c)
                })
            })),
        }
    }
}

// Public track IDs only. Local paths and private playlist IDs stay out of URLs.
fn public_track(uri: &str) -> Option<(Source, &str, &str)> {
    let (service, rest) = uri.split_once(':')?;
    let (kind, id) = rest.split_once(':')?;
    match (service, kind) {
        ("spotify", "track" | "episode")
            if id.len() == 22 && id.bytes().all(|c| c.is_ascii_alphanumeric()) =>
        {
            Some((Source::Spotify, id, kind))
        }
        ("ytm", "track")
            if id.len() == 11 && id.bytes().all(|c| c.is_ascii_alphanumeric() || b"_-".contains(&c)) =>
        {
            Some((Source::YouTube, id, kind))
        }
        _ => None,
    }
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum PresenceStatus { Disconnected, Ready, Accepted, Rejected }

#[derive(Clone)]
pub struct DiscordPresence {
    tx: Sender<Option<DiscordActivity>>,
    connected: Arc<AtomicU8>,
}

impl DiscordPresence {
    pub fn connected(&self) -> bool {
        matches!(self.status(), PresenceStatus::Ready | PresenceStatus::Accepted)
    }

    pub fn status(&self) -> PresenceStatus {
        match self.connected.load(Ordering::Relaxed) {
            1 => PresenceStatus::Ready, 2 => PresenceStatus::Accepted,
            3 => PresenceStatus::Rejected, _ => PresenceStatus::Disconnected,
        }
    }

    pub fn set(&self, activity: DiscordActivity) {
        let _ = self.tx.send(Some(activity));
    }

    pub fn clear(&self) {
        let _ = self.tx.send(None);
    }
}

pub const LUME_APPLICATION_ID: &str = "1587191792527482924";

const GITHUB_URL: &str = "https://github.com/multiseada2/lume-player";
const LUME_LOGO: &str =
    "https://raw.githubusercontent.com/multiseada2/lume-player/v5.0.0-pc.1/android/app/src/main/res/drawable-nodpi/lume_crystal.png";

pub fn configured_client_id() -> Option<String> {
    [
        std::env::var("LUME_DISCORD_CLIENT_ID").ok().as_deref(),
        option_env!("LUME_DISCORD_CLIENT_ID"),
        Some(LUME_APPLICATION_ID),
    ]
    .into_iter()
    .flatten()
    .map(str::trim)
    .find(|id| valid_client_id(id))
    .map(str::to_owned)
}

pub fn configured_asset() -> Option<String> {
    if let Ok(asset) = std::env::var("LUME_DISCORD_ASSET") {
        let trimmed = asset.trim();
        if !trimmed.is_empty() {
            return Some(trimmed.to_string());
        }
    }
    let path = data_dir().join("discord_asset.txt");
    let raw = fs::read_to_string(path).ok()?;
    let asset = raw.trim();
    (!asset.is_empty()).then(|| asset.to_string())
}

pub fn valid_client_id(id: &str) -> bool {
    let id = id.trim();
    id != "1583970475883626640"
        && (17..=20).contains(&id.len())
        && id.bytes().all(|b| b.is_ascii_digit())
}

/// Starts desktop Rich Presence using the configured application.
pub fn spawn(application_id: &str) -> Option<DiscordPresence> {
    let id = valid_client_id(application_id)
        .then(|| application_id.trim().to_owned())
        .or_else(configured_client_id)?;
    Some(spawn_with_client_id(&id, configured_asset()))
}

/// Performs only the IPC handshake (for diagnostics / CLI tests).
pub fn test_handshake(client_id: &str) -> bool {
    valid_client_id(client_id) && imp::connect_and_handshake(client_id.trim()).is_some()
}

/// Starts Rich Presence with an explicit client id (used by tests/CLI).
pub fn spawn_with_client_id(client_id: &str, asset: Option<String>) -> DiscordPresence {
    let (tx, rx) = mpsc::channel::<Option<DiscordActivity>>();
    let client_id = client_id.trim().to_string();
    let connected = Arc::new(AtomicU8::new(0));
    let status = connected.clone();
    thread::spawn(move || run_loop(client_id, asset, rx, status));
    DiscordPresence { tx, connected }
}

fn truncate_field(s: &str, max_chars: usize) -> String {
    let mut out = String::new();
    for (i, ch) in s.chars().enumerate() {
        if i >= max_chars {
            break;
        }
        out.push(ch);
    }
    out
}

fn activity_json(activity: &DiscordActivity, asset: Option<&str>) -> Value {
    let mut obj = serde_json::Map::new();
    obj.insert(
        "details".into(),
        json!(truncate_field(&activity.details, 128)),
    );
    obj.insert("type".into(), json!(2)); // Listening
    if !activity.state.is_empty() {
        obj.insert("state".into(), json!(truncate_field(&activity.state, 128)));
    }
    if let Some(start) = activity.start_timestamp {
        let mut times = json!({ "start": start });
        if let Some(end) = activity.end_timestamp.filter(|&end| end > start) {
            times["end"] = json!(end);
        }
        obj.insert("timestamps".into(), times);
    }
    let logo = asset.filter(|s| !s.is_empty()).unwrap_or(LUME_LOGO);
    let mut assets = if let Some(cover) = &activity.cover {
        json!({ "large_image": cover })
    } else {
        json!({ "large_image": logo })
    };
    if let Some(source) = activity.source {
        let (label, badge) = source.badge();
        assets["small_image"] = json!(badge);
        assets["small_text"] = json!(label);
    }
    if let Some(url) = &activity.link {
        obj.insert("details_url".into(), json!(url));
        if activity.cover.is_some() {
            assets["large_url"] = json!(url);
        }
    }
    obj.insert(
        "buttons".into(),
        json!([{ "label": "GitHub", "url": GITHUB_URL }]),
    );
    obj.insert("assets".into(), assets);
    Value::Object(obj)
}

fn set_activity_json(
    pid: u32,
    activity: Option<&DiscordActivity>,
    asset: Option<&str>,
    nonce: u64,
) -> Value {
    let act = match activity {
        Some(a) => activity_json(a, asset),
        None => Value::Null,
    };
    json!({
        "cmd": "SET_ACTIVITY",
        "args": { "pid": pid, "activity": act },
        "nonce": format!("lume-{nonce}")
    })
}

fn run_loop(
    client_id: String,
    asset: Option<String>,
    rx: Receiver<Option<DiscordActivity>>,
    status: Arc<AtomicU8>,
) {
    let mut conn: Option<imp::Pipe> = None;
    let mut desired: Option<DiscordActivity> = None;
    let mut dirty = false;
    let mut nonce = 1;
    let mut retry = Duration::from_secs(1);
    let mut next = std::time::Instant::now();
    loop {
        match rx.recv_timeout(Duration::from_millis(250)) {
            Ok(mut activity) => {
                while let Ok(latest) = rx.try_recv() { activity = latest; }
                desired = activity;
                dirty = true;
                if desired.is_none() { next = std::time::Instant::now(); }
            }
            Err(mpsc::RecvTimeoutError::Disconnected) => {
                if let Some(pipe) = conn.as_mut() { let _ = send_activity(pipe, pid(), None, asset.as_deref(), &mut nonce); }
                return;
            }
            Err(mpsc::RecvTimeoutError::Timeout) => {}
        }
        if conn.as_mut().is_some_and(|pipe| !pipe.is_connected()) {
            conn = None;
            dirty = desired.is_some();
            status.store(0, Ordering::Relaxed);
        }
        if std::time::Instant::now() < next { continue; }
        if conn.is_none() && desired.is_some() {
            conn = imp::connect_and_handshake(&client_id);
            if conn.is_none() {
                status.store(0, Ordering::Relaxed);
                next = std::time::Instant::now() + retry;
                retry = (retry * 2).min(Duration::from_secs(30));
                continue;
            }
            status.store(1, Ordering::Relaxed);
            retry = Duration::from_secs(1);
            dirty = true;
        }
        if dirty {
            if let Some(pipe) = conn.as_mut() {
                match send_activity(pipe, pid(), desired.as_ref(), asset.as_deref(), &mut nonce) {
                    Ok(_) => status.store(if desired.is_some() { 2 } else { 1 }, Ordering::Relaxed),
                    Err(SendError::Rejected) => { status.store(3, Ordering::Relaxed); }
                    Err(SendError::Transport) => { conn = None; status.store(0, Ordering::Relaxed); }
                }
                // A rejected activity is not resent forever; wait for a new state.
                next = std::time::Instant::now() + Duration::from_secs(5);
            }
            dirty = conn.is_none() && desired.is_some();
        } else if let Some(pipe) = conn.as_mut() {
            pipe.drain_available();
        }
    }
}

fn pid() -> u32 {
    std::process::id()
}

#[derive(Debug)]
enum SendError { Transport, Rejected }

fn send_activity(
    pipe: &mut imp::Pipe,
    pid: u32,
    activity: Option<&DiscordActivity>,
    asset: Option<&str>,
    nonce: &mut u64,
) -> Result<Value, SendError> {
    let msg = set_activity_json(pid, activity, asset, *nonce);
    try_candidates(msg, asset, nonce, |request| exchange_request(pipe, request))
}

/// Each rejection removes only the next optional presentation feature.
fn fallback(mut msg: Value, stage: usize, asset: Option<&str>) -> Value {
    let activity = &mut msg["args"]["activity"];
    if let Some(fields) = activity.as_object_mut() {
        match stage {
            1 => { fields.remove("buttons"); fields.remove("details_url");
                if let Some(assets) = fields.get_mut("assets").and_then(Value::as_object_mut) { assets.remove("large_url"); } }
            2 => { if let Some(assets) = fields.get_mut("assets").and_then(Value::as_object_mut) {
                assets.remove("small_image"); assets.remove("small_text");
            } }
            3 => { fields.insert("assets".into(), json!({"large_image": asset.unwrap_or(LUME_LOGO)})); }
            4 => { fields.remove("assets"); }
            _ => {}
        }
    }
    msg
}

fn try_candidates(mut msg: Value, asset: Option<&str>, nonce: &mut u64,
    mut exchange: impl FnMut(&Value) -> Result<Option<Value>, ()>) -> Result<Value, SendError> {
    let attempts = if msg["args"]["activity"].is_null() { 1 } else { 5 };
    for stage in 0..attempts {
        msg = fallback(msg, stage, asset);
        msg["nonce"] = json!(format!("lume-{}", *nonce));
        *nonce = nonce.wrapping_add(1);
        if let Some(reply) = exchange(&msg).map_err(|_| SendError::Transport)? { return Ok(reply); }
    }
    Err(SendError::Rejected)
}

fn exchange_request(pipe: &mut imp::Pipe, msg: &Value) -> Result<Option<Value>, ()> {
    pipe.write_frame(1, &serde_json::to_vec(msg).map_err(|_| ())?)?;
    for _ in 0..5 {
        let (op, bytes) = pipe.read_frame(Duration::from_secs(2)).ok_or(())?;
        match op {
            3 => pipe.write_frame(4, &bytes)?,
            1 => {
                let v: Value = serde_json::from_slice(&bytes).map_err(|_| ())?;
                if let Some(ok) = accepted(&v, msg) { return Ok(ok.then_some(v)); }
            }
            _ => return Err(()),
        }
    }
    Err(())
}

fn ready(payload: &[u8]) -> bool {
    serde_json::from_slice::<Value>(payload).is_ok_and(|v| v["evt"] == "READY")
}

fn accepted(reply: &Value, request: &Value) -> Option<bool> {
    if reply["nonce"] != request["nonce"] {
        return None;
    }
    Some(reply["cmd"] == "SET_ACTIVITY" && reply["evt"] != "ERROR")
}

#[cfg(windows)]
mod imp {
    use std::ffi::c_void;
    use std::ptr;
    use std::time::Duration;

    type Handle = *mut c_void;
    const INVALID_HANDLE_VALUE: Handle = -1isize as Handle;
    const GENERIC_READ: u32 = 0x8000_0000;
    const GENERIC_WRITE: u32 = 0x4000_0000;
    const OPEN_EXISTING: u32 = 3;

    #[link(name = "kernel32")]
    extern "system" {
        fn CreateFileW(
            name: *const u16,
            access: u32,
            share: u32,
            sa: *mut c_void,
            disposition: u32,
            flags: u32,
            template: Handle,
        ) -> Handle;
        fn WriteFile(
            handle: Handle,
            buf: *const u8,
            len: u32,
            written: *mut u32,
            overlapped: *mut c_void,
        ) -> i32;
        fn ReadFile(
            handle: Handle,
            buf: *mut u8,
            len: u32,
            read: *mut u32,
            overlapped: *mut c_void,
        ) -> i32;
        fn PeekNamedPipe(
            handle: Handle,
            buf: *mut c_void,
            len: u32,
            read: *mut u32,
            avail: *mut u32,
            left: *mut u32,
        ) -> i32;
        fn CloseHandle(handle: Handle) -> i32;
    }

    pub struct Pipe {
        handle: Handle,
    }

    unsafe impl Send for Pipe {}

    impl Drop for Pipe {
        fn drop(&mut self) {
            unsafe {
                CloseHandle(self.handle);
            }
        }
    }

    impl Pipe {
        pub fn write_frame(&mut self, op: u32, payload: &[u8]) -> Result<(), ()> {
            let mut header = [0u8; 8];
            header[0..4].copy_from_slice(&op.to_le_bytes());
            header[4..8].copy_from_slice(&(payload.len() as u32).to_le_bytes());
            self.write_all(&header)?;
            self.write_all(payload)
        }

        fn write_all(&mut self, mut data: &[u8]) -> Result<(), ()> {
            while !data.is_empty() {
                let mut written = 0u32;
                let ok = unsafe {
                    WriteFile(
                        self.handle,
                        data.as_ptr(),
                        data.len() as u32,
                        &mut written,
                        ptr::null_mut(),
                    )
                };
                if ok == 0 || written == 0 {
                    return Err(());
                }
                data = &data[written as usize..];
            }
            Ok(())
        }

        /// Reads a complete frame if one is available, otherwise `None`.
        pub fn read_frame(&mut self, timeout: Duration) -> Option<(u32, Vec<u8>)> {
            let mut header = [0u8; 8];
            if !self.read_exact_timeout(&mut header, timeout) {
                return None;
            }
            let op = u32::from_le_bytes(header[0..4].try_into().ok()?);
            let len = u32::from_le_bytes(header[4..8].try_into().ok()?) as usize;
            if len > 1024 * 1024 {
                return None;
            }
            let mut payload = vec![0u8; len];
            if len > 0 && !self.read_exact_timeout(&mut payload, timeout) {
                return None;
            }
            Some((op, payload))
        }

        fn read_exact_timeout(&mut self, buf: &mut [u8], timeout: Duration) -> bool {
            let start = std::time::Instant::now();
            let mut got = 0usize;
            while got < buf.len() {
                let mut avail = 0u32;
                let peeked = unsafe {
                    PeekNamedPipe(
                        self.handle,
                        ptr::null_mut(),
                        0,
                        ptr::null_mut(),
                        &mut avail,
                        ptr::null_mut(),
                    )
                };
                if peeked == 0 {
                    return false;
                }
                if avail > 0 {
                    let mut read = 0u32;
                    let want = ((buf.len() - got) as u32).min(avail);
                    let ok = unsafe {
                        ReadFile(
                            self.handle,
                            buf[got..].as_mut_ptr(),
                            want,
                            &mut read,
                            ptr::null_mut(),
                        )
                    };
                    if ok == 0 || read == 0 {
                        return false;
                    }
                    got += read as usize;
                    continue;
                }
                if start.elapsed() > timeout {
                    return false;
                }
                std::thread::sleep(Duration::from_millis(5));
            }
            true
        }

        pub fn is_connected(&mut self) -> bool {
            let mut avail = 0u32;
            let ok = unsafe {
                PeekNamedPipe(
                    self.handle,
                    ptr::null_mut(),
                    0,
                    ptr::null_mut(),
                    &mut avail,
                    ptr::null_mut(),
                )
            };
            ok != 0
        }

        pub fn drain_available(&mut self) {
            while self.is_connected() {
                let mut avail = 0u32;
                let ok = unsafe {
                    PeekNamedPipe(
                        self.handle,
                        ptr::null_mut(),
                        0,
                        ptr::null_mut(),
                        &mut avail,
                        ptr::null_mut(),
                    )
                };
                if ok == 0 || avail == 0 {
                    return;
                }
                // Discord may ping while the same track plays for several minutes.
                match self.read_frame(Duration::from_secs(2)) {
                    Some((3, payload)) => {
                        if self.write_frame(4, &payload).is_err() {
                            return;
                        }
                    }
                    Some((2, _)) | None => return,
                    _ => {}
                }
            }
        }
    }

    fn open_pipe(index: usize) -> Option<Pipe> {
        let path: Vec<u16> = format!("\\\\.\\pipe\\discord-ipc-{index}")
            .encode_utf16()
            .chain(std::iter::once(0))
            .collect();
        let handle = unsafe {
            CreateFileW(
                path.as_ptr(),
                GENERIC_READ | GENERIC_WRITE,
                0,
                ptr::null_mut(),
                OPEN_EXISTING,
                0,
                ptr::null_mut(),
            )
        };
        if handle == INVALID_HANDLE_VALUE || handle.is_null() {
            None
        } else {
            Some(Pipe { handle })
        }
    }

    pub fn connect_and_handshake(client_id: &str) -> Option<Pipe> {
        for index in 0..10 {
            let Some(mut pipe) = open_pipe(index) else {
                continue;
            };
            let handshake = serde_json::json!({ "v": 1, "client_id": client_id }).to_string();
            if pipe.write_frame(0, handshake.as_bytes()).is_err() {
                continue;
            }
            let Some((op, payload)) = pipe.read_frame(Duration::from_secs(2)) else {
                continue;
            };
            if op != 1 {
                continue;
            }
            if super::ready(&payload) {
                return Some(pipe);
            }
        }
        None
    }
}

#[cfg(unix)]
mod imp {
    use std::io::{ErrorKind, Read, Write};
    use std::os::unix::net::UnixStream;
    use std::path::PathBuf;
    use std::time::Duration;

    pub struct Pipe {
        stream: UnixStream,
    }

    impl Pipe {
        pub fn write_frame(&mut self, op: u32, payload: &[u8]) -> Result<(), ()> {
            let mut header = [0u8; 8];
            header[0..4].copy_from_slice(&op.to_le_bytes());
            header[4..8].copy_from_slice(&(payload.len() as u32).to_le_bytes());
            let _ = self.stream.set_write_timeout(Some(Duration::from_secs(2)));
            self.stream.write_all(&header).map_err(|_| ())?;
            self.stream.write_all(payload).map_err(|_| ())
        }

        pub fn read_frame(&mut self, timeout: Duration) -> Option<(u32, Vec<u8>)> {
            let _ = self
                .stream
                .set_read_timeout(Some(timeout.max(Duration::from_millis(10))));
            let mut header = [0u8; 8];
            self.stream.read_exact(&mut header).ok()?;
            let op = u32::from_le_bytes(header[0..4].try_into().ok()?);
            let len = u32::from_le_bytes(header[4..8].try_into().ok()?) as usize;
            if len > 1024 * 1024 {
                return None;
            }
            let mut payload = vec![0u8; len];
            if len > 0 && self.stream.read_exact(&mut payload).is_err() {
                return None;
            }
            Some((op, payload))
        }

        pub fn is_connected(&mut self) -> bool {
            if self.stream.set_nonblocking(true).is_err() {
                return false;
            }
            use std::os::fd::AsRawFd;
            let mut probe = [0u8; 1];
            let read = unsafe { libc::recv(self.stream.as_raw_fd(), probe.as_mut_ptr().cast(), 1, libc::MSG_PEEK) };
            let alive = read > 0 || (read < 0 && std::io::Error::last_os_error().kind() == ErrorKind::WouldBlock);
            let _ = self.stream.set_nonblocking(false);
            alive
        }

        pub fn drain_available(&mut self) {
            use std::os::fd::AsRawFd;
            let mut header = [0u8; 8];
            let read = unsafe { libc::recv(self.stream.as_raw_fd(), header.as_mut_ptr().cast(), 8, libc::MSG_PEEK | libc::MSG_DONTWAIT) };
            if read < 8 { return; }
            if let Some((3, payload)) = self.read_frame(Duration::from_secs(2)) {
                let _ = self.write_frame(4, &payload);
            }

        }
    }

    #[cfg(test)]
    pub fn test_pair() -> (Pipe,Pipe) {
        let (a,b)=UnixStream::pair().unwrap();
        (Pipe{stream:a},Pipe{stream:b})
    }

    fn socket_paths(index: usize) -> Vec<PathBuf> {
        let name = format!("discord-ipc-{index}");
        let mut dirs: Vec<PathBuf> = Vec::new();
        for key in ["XDG_RUNTIME_DIR", "TMPDIR"] {
            if let Some(dir) = std::env::var_os(key).filter(|v| !v.is_empty()) {
                dirs.push(PathBuf::from(&dir));
                dirs.push(
                    PathBuf::from(&dir)
                        .join("app")
                        .join("com.discordapp.Discord"),
                );
                dirs.push(PathBuf::from(&dir).join("snap.discord"));
            }
        }
        if let Some(home) = std::env::var_os("HOME").filter(|v| !v.is_empty()) {
            let support = PathBuf::from(home)
                .join("Library")
                .join("Application Support");
            for app in ["discord", "discordcanary", "discordptb"] {
                dirs.push(support.join(app));
            }
        }
        dirs.push(PathBuf::from("/tmp"));
        dirs.sort();
        dirs.dedup();
        dirs.into_iter().map(|d| d.join(&name)).collect()
    }

    pub fn connect_and_handshake(client_id: &str) -> Option<Pipe> {
        for index in 0..10 {
            for path in socket_paths(index) {
                let Ok(stream) = UnixStream::connect(&path) else {
                    continue;
                };
                let mut pipe = Pipe { stream };
                let handshake = serde_json::json!({ "v": 1, "client_id": client_id }).to_string();
                if pipe.write_frame(0, handshake.as_bytes()).is_err() {
                    continue;
                }
                let Some((op, payload)) = pipe.read_frame(Duration::from_secs(2)) else {
                    continue;
                };
                if op != 1 {
                    continue;
                }
                if super::ready(&payload) {
                    return Some(pipe);
                }
            }
        }
        None
    }
}

#[cfg(not(any(windows, unix)))]
mod imp {
    use std::time::Duration;

    pub struct Pipe;

    impl Pipe {
        pub fn write_frame(&mut self, _op: u32, _payload: &[u8]) -> Result<(), ()> {
            Err(())
        }
        pub fn is_connected(&mut self) -> bool {
            false
        }
        pub fn read_frame(&mut self, _timeout: Duration) -> Option<(u32, Vec<u8>)> {
            None
        }
        pub fn drain_available(&mut self) {}
    }

    pub fn connect_and_handshake(_client_id: &str) -> Option<Pipe> {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn fallbacks_keep_cover_until_last_resort_and_stop_on_acceptance() {
        let activity = DiscordActivity::for_track(&Track { uri: "ytm:track:a1_b2-c3d4e".into(), title: "Example".into(), ..Default::default() }, 0, 120000);
        for accepted_at in 0..5 {
            let mut requests = Vec::new();
            let result = try_candidates(set_activity_json(1, Some(&activity), None, 0), None, &mut 0, |request| {
                requests.push(request.clone());
                Ok((requests.len() == accepted_at + 1).then(|| json!({"ok":true})))
            });
            assert!(result.is_ok());
            assert_eq!(requests.len(), accepted_at + 1);
            for (stage, request) in requests.iter().enumerate() {
                let a=&request["args"]["activity"];
                assert_eq!(a["details"], "YouTube Music · Example");
                if stage >= 1 { assert!(a.get("buttons").is_none()); assert!(a.get("details_url").is_none()); }
                if stage >= 2 { assert!(a["assets"].get("small_image").is_none()); }
                if stage < 3 { assert_eq!(a["assets"]["large_image"], activity.cover.as_deref().unwrap()); }
                if stage == 3 { assert_eq!(a["assets"]["large_image"], LUME_LOGO); }
                if stage == 4 { assert!(a.get("assets").is_none()); }
            }
        }
        let mut attempts=0;
        assert!(try_candidates(set_activity_json(1,Some(&activity),None,0),None,&mut 0, |_|{ attempts+=1; Ok(None) }).is_err());
        assert_eq!(attempts,5);
        attempts=0;
        assert!(try_candidates(set_activity_json(1,Some(&activity),None,0),None,&mut 0, |_|{ attempts+=1; Err(()) }).is_err());
        assert_eq!(attempts,1);
    }

    #[cfg(unix)]
    #[test]
    fn ipc_confirms_activity_and_responds_to_ping_during_fallback() {
        let (mut client,mut server)=imp::test_pair();
        let peer=std::thread::spawn(move||{
            for stage in 0..3 {
                let (op,data)=server.read_frame(Duration::from_secs(2)).unwrap();
                assert_eq!(op,1);
                let request:Value=serde_json::from_slice(&data).unwrap();
                assert_eq!(request["cmd"],"SET_ACTIVITY");
                assert_eq!(request["args"]["activity"]["details"],"YouTube Music · Synthetic video");
                assert!(request["args"]["activity"]["assets"]["large_image"].is_string());
                server.write_frame(3,b"synthetic-ping").unwrap();
                assert_eq!(server.read_frame(Duration::from_secs(2)).unwrap(),(4,b"synthetic-ping".to_vec()));
                let mut response=json!({"cmd":"SET_ACTIVITY","nonce":request["nonce"]});
                if stage<2 {response["evt"]=json!("ERROR");}
                server.write_frame(1,&serde_json::to_vec(&response).unwrap()).unwrap();
            }
        });
        let activity=DiscordActivity::for_track(&Track{uri:"ytm:track:a1_b2-c3d4e".into(),title:"Synthetic video".into(),..Default::default()},2000,90000);
        assert!(send_activity(&mut client,42,Some(&activity),None,&mut 1).is_ok());
        peer.join().unwrap();
    }

    #[test]
    fn validates_client_id() {
        assert!(valid_client_id(LUME_APPLICATION_ID));
        assert_eq!(LUME_APPLICATION_ID, "1587191792527482924");
        assert!(valid_client_id("302050872383242240"));
        assert!(valid_client_id("123456789012345678"));
        assert!(!valid_client_id("12345"));
        assert!(!valid_client_id("PASTE_DISCORD_APP_CLIENT_ID"));
        assert!(!valid_client_id("30205087238324224a"));
        assert!(!valid_client_id(""));
    }

    #[test]
    fn upstream_application_id_is_rejected() {
        assert!(!valid_client_id("1583970475883626640"));
    }

    #[test]
    fn activity_payload_shape() {
        let act = DiscordActivity {
            details: "Song".into(),
            state: "Artist".into(),
            start_timestamp: Some(123),
            ..Default::default()
        };
        let v = activity_json(&act, Some("logo"));
        assert_eq!(v["type"], 2);
        assert_eq!(v["details"], "Song");
        assert_eq!(v["state"], "Artist");
        assert_eq!(v["timestamps"]["start"], 123);
        assert_eq!(v["assets"]["large_image"], "logo");
        let payload = set_activity_json(42, Some(&act), None, 7);
        assert_eq!(payload["cmd"], "SET_ACTIVITY");
        assert_eq!(payload["args"]["pid"], 42);
        assert_eq!(payload["nonce"], "lume-7");
        assert_eq!(
            accepted(&json!({"cmd":"SET_ACTIVITY","nonce":"lume-7"}), &payload),
            Some(true)
        );
        assert_eq!(
            accepted(
                &json!({"cmd":"SET_ACTIVITY","evt":"ERROR","nonce":"lume-7"}),
                &payload
            ),
            Some(false)
        );
        assert_eq!(accepted(&json!({"nonce":"other"}), &payload), None);
        let clear = set_activity_json(42, None, None, 8);
        assert!(clear["args"]["activity"].is_null());
    }

    #[test]
    fn listening_activity() {
        let track = Track {
            uri: "spotify:track:0123456789abcdefghijkL".into(),
            title: "Test track".into(),
            artist_names: "Artist".into(),
            art: crate::catalog::ImageSet {
                sources: vec![crate::catalog::ImageSource {
                    url: "https://i.scdn.co/image/abc123".into(),
                    ..Default::default()
                }],
            },
            album: Some(crate::catalog::AlbumRef {
                uri: "spotify:album:0123456789abcdefghijkL".into(),
                name: "Test album".into(),
            }),
            ..Default::default()
        };
        let activity = DiscordActivity::for_track(&track, 25_000, 180_000);
        let json = activity_json(&activity, None);
        assert_eq!(
            json["assets"]["large_image"],
            "https://i.scdn.co/image/abc123"
        );
        assert_eq!(json["assets"]["small_text"], "Spotify");
        assert_eq!(json["assets"]["small_image"], Source::Spotify.badge().1);
        assert!(json["assets"].get("large_text").is_none());
        assert_eq!(
            json["buttons"],
            json!([{"label": "GitHub", "url": GITHUB_URL}])
        );
        assert_eq!(
            json["details_url"],
            "https://open.spotify.com/track/0123456789abcdefghijkL"
        );
        assert_eq!(json["assets"]["large_url"], json["details_url"]);
        assert_eq!(
            activity.end_timestamp.unwrap() - activity.start_timestamp.unwrap(),
            180
        );
        let long_tail = DiscordActivity::for_track(&track, 25_000, 180_900);
        assert_eq!(long_tail.end_timestamp.unwrap() - long_tail.start_timestamp.unwrap(), 180);
        assert_eq!(json["state"], "Artist");
        let local = Track {
            uri: "spotify:local:private".into(),
            ..track
        };
        let local = activity_json(&DiscordActivity::for_track(&local, 0, 0), None);
        assert_eq!(local["buttons"], json["buttons"]);
        assert!(local.get("details_url").is_none());
        assert!(local["assets"].get("large_url").is_none());
        assert_eq!(local["assets"]["large_image"], LUME_LOGO);
        assert!(public_track("spotify:episode:0123456789abcdefghijkL").is_some());
        assert!(public_track("spotify:track:0123456789abcdefghijkL?token").is_none());
        assert!(ready(br#"{"evt":"READY"}"#));
        assert!(!ready(br#"{"evt":"ERROR","data":"READY"}"#));
    }

    #[test]
    fn youtube_activity_keeps_its_source_and_art_when_paused() {
        let mut track = Track {
            uri: "ytm:track:a1_b2-c3d4e".into(),
            title: "Track".into(),
            artist_names: "Channel".into(),
            ..Default::default()
        };
        let activity = DiscordActivity::for_track(&track, 2_000, 120_000).paused();
        let payload = activity_json(&activity, None);
        assert_eq!(payload["state"], "⏸ Channel");
        assert!(payload.get("timestamps").is_none());
        assert_eq!(payload["assets"]["small_text"], "YouTube Music");
        assert_eq!(payload["assets"]["large_image"], "https://i.ytimg.com/vi/a1_b2-c3d4e/hqdefault.jpg");
        assert_eq!(payload["details_url"], "https://music.youtube.com/watch?v=a1_b2-c3d4e");
        assert!(public_track("ytm:track:a1_b2-c3d4e?private").is_none());

        track.art.sources.push(crate::catalog::ImageSource {
            url: "https://lh3.googleusercontent.com/album_art=w480-h480".into(),
            ..Default::default()
        });
        let resumed = activity_json(&DiscordActivity::for_track(&track, 2_000, 120_000), None);
        assert_eq!(resumed["assets"]["large_image"], track.art.sources[0].url);
        assert_eq!(resumed["state"], "Channel");
        assert!(resumed.get("timestamps").is_some());
    }

    #[test]
    #[ignore = "briefly sets and clears a diagnostic activity in Discord desktop"]
    fn live_discord_application() {
        let id = configured_client_id().expect("LUME_DISCORD_CLIENT_ID");
        let mut pipe = imp::connect_and_handshake(&id).expect("Discord READY");
        let mut nonce = 1;
        let mut activity = DiscordActivity::now("Lume", "Rich Presence");
        activity.end_timestamp = activity.start_timestamp.map(|s| s + 60);
        activity.link = Some("https://open.spotify.com/".into());
        let reply = send_activity(&mut pipe, pid(), Some(&activity), None, &mut nonce);
        let cleared = send_activity(&mut pipe, pid(), None, None, &mut nonce);
        let data = &reply.expect("SET_ACTIVITY rejected")["data"];
        assert!(cleared.is_ok(), "clear rejected");
        assert_eq!(data["application_id"], id);
        assert_eq!(data["type"], 2);
        assert!(data["assets"]["large_image"].is_string());
        let start = data["timestamps"]["start"].as_u64().unwrap();
        let end = data["timestamps"]["end"].as_u64().unwrap();
        assert!(matches!(end - start, 60 | 60_000));
        assert_eq!(data["buttons"], json!(["GitHub"]));
        if let Some(urls) = data["metadata"].get("button_urls") {
            assert_eq!(urls, &json!([GITHUB_URL]));
        }
    }

    #[test]
    fn long_fields_are_truncated() {
        let s = "я".repeat(200);
        let out = truncate_field(&s, 128);
        assert_eq!(out.chars().count(), 128);
    }
}
