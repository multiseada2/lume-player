//! Lyrics loader for YouTube Music tracks: queries LRCLIB (word/line synced) and
//! YouTube Music's own Lyrics tab (`MPLY...`) in parallel and picks the best match.

use crate::catalog::Track;
use crate::error::SpotifyError;
use crate::lyrics::{best_lrclib_search, parse_lrclib, precision, LyricLine, Lyrics};
use crate::ytm::{catalog::load_track, ytm_id, YtmClient};
use serde_json::{json, Value};
use std::time::Duration;

const LRCLIB_AGENT: &str = concat!(
    "Lume/",
    env!("CARGO_PKG_VERSION"),
    " (https://github.com/multiseada2/lume-player)"
);

pub async fn load_ytm_lyrics(
    client: &YtmClient,
    known: Option<&Track>,
    track_uri: &str,
) -> Result<Lyrics, SpotifyError> {
    let video_id = ytm_id(track_uri).unwrap_or(track_uri);
    let track = match known {
        Some(t) if !t.title.is_empty() => Some(t.clone()),
        _ => load_track(client, track_uri).await.ok(),
    };

    let (yt_plain, lrclib) = tokio::join!(
        fetch_ytm_plain_lyrics(client, video_id),
        fetch_lrclib_for_track(client, track.as_ref()),
    );

    match (lrclib, yt_plain) {
        (Some(a), Some(b)) => Ok(if precision(&a) >= precision(&b) { a } else { b }),
        (Some(a), None) => Ok(a),
        (None, Some(b)) => Ok(b),
        (None, None) => Err(SpotifyError::Status {
            status: 404,
            body: "No lyrics found for this track".into(),
        }),
    }
}

async fn fetch_ytm_plain_lyrics(client: &YtmClient, video_id: &str) -> Option<Lyrics> {
    let watch = client
        .call("next", json!({ "videoId": video_id }))
        .await
        .ok()?;
    let tabs = watch["contents"]["singleColumnMusicWatchNextResultsRenderer"]["tabbedRenderer"]
        ["watchNextTabbedResultsRenderer"]["tabs"]
        .as_array()?;
    let browse_id = tabs
        .iter()
        .filter_map(|t| t["tabRenderer"]["endpoint"]["browseEndpoint"]["browseId"].as_str())
        .find(|id| id.starts_with("MPLY"))?;
    let page = client
        .call("browse", json!({ "browseId": browse_id }))
        .await
        .ok()?;
    let text: String = page["contents"]["sectionListRenderer"]["contents"]
        .as_array()?
        .iter()
        .flat_map(|s| {
            s["musicDescriptionShelfRenderer"]["description"]["runs"]
                .as_array()
                .map(Vec::as_slice)
                .unwrap_or_default()
        })
        .filter_map(|r| r["text"].as_str())
        .collect();
    let lines: Vec<LyricLine> = text
        .lines()
        .map(str::trim)
        .filter(|l| !l.is_empty())
        .map(|l| LyricLine {
            words: l.to_owned(),
            ..Default::default()
        })
        .collect();
    (!lines.is_empty()).then(|| Lyrics {
        sync_type: "UNSYNCED".into(),
        lines,
        provider: Some("ytm".into()),
        provider_display_name: Some("YouTube Music".into()),
        ..Default::default()
    })
}

async fn fetch_lrclib_for_track(client: &YtmClient, track: Option<&Track>) -> Option<Lyrics> {
    let t = track?;
    let artist = t
        .artists
        .first()
        .map(|a| a.name.as_str())
        .unwrap_or(t.artist_names.as_str());
    let title = clean_title(&t.title);
    let album = t.album.as_ref().map_or("", |a| a.name.as_str());
    let seconds = (t.duration_ms as f64 / 1000.).round().to_string();

    let mut params = vec![("track_name", title.as_str()), ("artist_name", artist)];
    if !album.is_empty() {
        params.push(("album_name", album));
    }
    if t.duration_ms > 0 {
        params.push(("duration", seconds.as_str()));
    }
    let first = if let Ok(url) = reqwest::Url::parse_with_params("https://lrclib.net/api/get", &params) {
        client
            .http()
            .get(url)
            .header("User-Agent", LRCLIB_AGENT)
            .timeout(Duration::from_secs(6))
            .send()
            .await
            .ok()
            .filter(|r| r.status().is_success())?
            .json::<Value>()
            .await
            .ok()
            .and_then(|v| parse_lrclib(&v))
    } else {
        None
    };

    if first.as_ref().is_some_and(|l| precision(l) >= 3) {
        return first;
    }

    let search_url = reqwest::Url::parse_with_params(
        "https://lrclib.net/api/search",
        [("track_name", title.as_str()), ("artist_name", artist)],
    )
    .ok()?;
    let improved = match client
        .http()
        .get(search_url)
        .header("User-Agent", LRCLIB_AGENT)
        .timeout(Duration::from_secs(6))
        .send()
        .await
    {
        Ok(resp) if resp.status().is_success() => resp
            .json::<Value>()
            .await
            .ok()
            .and_then(|v| {
                let arr = v.as_array()?;
                if t.duration_ms > 0 {
                    best_lrclib_search(arr, t.duration_ms)
                } else {
                    arr.iter().find_map(parse_lrclib)
                }
            }),
        _ => None,
    };

    match (improved, first) {
        (Some(best), Some(first)) if precision(&best) > precision(&first) => Some(best),
        (Some(best), None) => Some(best),
        (_, first) => first,
    }
}

fn clean_title(raw: &str) -> String {
    let mut s = raw.split(" | ").next().unwrap_or(raw).trim().to_owned();
    for suffix in [
        "(Official Music Video)",
        "(Official Video)",
        "(Official Audio)",
        "(Official Lyric Video)",
        "(Lyric Video)",
        "[Official Video]",
        "[Official Audio]",
    ] {
        if let Some(idx) = s.to_lowercase().find(&suffix.to_lowercase()) {
            s.truncate(idx);
            s = s.trim().to_owned();
        }
    }
    s
}
