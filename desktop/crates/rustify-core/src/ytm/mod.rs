//! YouTube Music backend ported from ytm-rs (Aeri) and adapted to Lume's catalog,
//! streaming audio, and lyrics types so both Spotify and YouTube Music share one UI.

pub mod api;
pub mod account;
pub mod catalog;
pub mod lyrics;
pub mod stream;

pub use api::YtmClient;

pub const YTM_PREFIX: &str = "ytm:";

/// Audio cache format codes used for YouTube Music streams.
pub const FORMAT_AAC_128: u32 = 201;
pub const FORMAT_AAC_HLS: u32 = 202;
pub const FORMAT_AAC_LOW: u32 = 203;

pub fn is_ytm_uri(uri: &str) -> bool {
    uri.starts_with(YTM_PREFIX)
}

pub fn ytm_kind(uri: &str) -> Option<&str> {
    let rest = uri.strip_prefix(YTM_PREFIX)?;
    rest.split(':').next()
}

pub fn ytm_id(uri: &str) -> Option<&str> {
    let rest = uri.strip_prefix(YTM_PREFIX)?;
    let (_, id) = rest.split_once(':')?;
    (!id.is_empty()).then_some(id)
}

pub fn track_uri(video_id: &str) -> String {
    format!("ytm:track:{video_id}")
}

pub fn album_uri(browse_id: &str) -> String {
    format!("ytm:album:{browse_id}")
}

pub fn artist_uri(browse_id: &str) -> String {
    format!("ytm:artist:{browse_id}")
}

pub fn playlist_uri(playlist_id: &str) -> String {
    let id = playlist_id.strip_prefix("VL").unwrap_or(playlist_id);
    format!("ytm:playlist:{id}")
}

pub fn mood_uri(params: &str) -> String {
    format!("ytm:mood:{params}")
}

/// Parses a music.youtube.com / youtube.com URL or `ytm:` URI into a normalized `ytm:` URI.
pub fn parse_link(raw: &str) -> Option<String> {
    let raw = raw.trim();
    if is_ytm_uri(raw) {
        let kind = ytm_kind(raw)?;
        let id = ytm_id(raw)?;
        if matches!(kind, "track" | "album" | "artist" | "playlist" | "mood") && !id.is_empty() {
            return Some(raw.to_owned());
        }
        return None;
    }
    let url = reqwest::Url::parse(raw).ok()?;
    let host = url.host_str()?;
    let is_yt = matches!(
        host,
        "music.youtube.com" | "www.youtube.com" | "youtube.com" | "m.youtube.com" | "youtu.be"
    );
    if !is_yt {
        return None;
    }
    if host == "youtu.be" {
        let id = url.path().trim_matches('/');
        return (!id.is_empty()).then(|| track_uri(id));
    }
    let path = url.path().trim_matches('/');
    if path == "watch" {
        if let Some((_, v)) = url.query_pairs().find(|(k, _)| k == "v") {
            if !v.is_empty() {
                return Some(track_uri(&v));
            }
        }
    }
    if path == "playlist" {
        if let Some((_, list)) = url.query_pairs().find(|(k, _)| k == "list") {
            if !list.is_empty() {
                return Some(playlist_uri(&list));
            }
        }
    }
    if let Some(id) = path.strip_prefix("browse/") {
        if id.starts_with("MPREb_") {
            return Some(album_uri(id));
        }
        if id.starts_with("UC") {
            return Some(artist_uri(id));
        }
        if let Some(pl) = id.strip_prefix("VL") {
            return Some(playlist_uri(pl));
        }
    }
    if let Some(id) = path.strip_prefix("channel/") {
        if !id.is_empty() {
            return Some(artist_uri(id));
        }
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_ytm_links_and_uris() {
        assert_eq!(
            parse_link("https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=abc"),
            Some("ytm:track:dQw4w9WgXcQ".into())
        );
        assert_eq!(
            parse_link("https://music.youtube.com/playlist?list=PL12345"),
            Some("ytm:playlist:PL12345".into())
        );
        assert_eq!(
            parse_link("https://music.youtube.com/browse/MPREb_abc123"),
            Some("ytm:album:MPREb_abc123".into())
        );
        assert_eq!(
            parse_link("https://music.youtube.com/channel/UC12345"),
            Some("ytm:artist:UC12345".into())
        );
        assert_eq!(
            parse_link("https://youtu.be/dQw4w9WgXcQ"),
            Some("ytm:track:dQw4w9WgXcQ".into())
        );
        assert_eq!(parse_link("ytm:track:abc"), Some("ytm:track:abc".into()));
        assert_eq!(parse_link("spotify:track:abc"), None);
    }
}
