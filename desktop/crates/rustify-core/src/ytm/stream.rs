//! Streams YouTube Music audio into `GrowingAudio` + `AudioCache` so it plays
//! through the exact same `rustify-audio` output, equalizer, spectrum, and cache
//! pipeline as Spotify tracks.

use crate::cache::AudioCache;
use crate::error::SpotifyError;
use crate::ytm::api::{YtmClient, IOS_PRODUCER_UA, VISIONOS_UA};
use crate::ytm::{ytm_id, FORMAT_AAC_128, FORMAT_AAC_HLS, FORMAT_AAC_LOW};
use rustify_audio::GrowingAudio;
use std::sync::Arc;
use std::time::Duration;

const RANGE_CHUNK: u64 = 512 * 1024;
const FIRST_CHUNK: u64 = 128 * 1024;

fn ytm_err(msg: impl Into<String>) -> SpotifyError {
    SpotifyError::Io(std::io::Error::other(msg.into()))
}

/// Streams a `ytm:track:<video_id>` into `GrowingAudio` and commits it to `cache`.
/// Calls `ready(format, audio)` as soon as the container format is determined so
/// playback starts immediately while the remaining bytes download.
pub async fn stream_ytm_audio<R: FnOnce(u32, Arc<GrowingAudio>)>(
    client: &YtmClient,
    track_uri: &str,
    cache: Option<&AudioCache>,
    ready: R,
) -> Result<(u32, Arc<GrowingAudio>), SpotifyError> {
    let video_id = ytm_id(track_uri).ok_or_else(|| ytm_err("invalid YouTube Music track URI"))?;

    // Try visionOS first (direct unciphered AAC-LC + HLS fallback), then iOS Producer (Made for Kids).
    let (resp, ua) = match client.player_visionos(video_id).await {
        Ok(r) => (r, VISIONOS_UA),
        Err(first_err) => match client.player_ios_producer(video_id).await {
            Ok(r) => (r, IOS_PRODUCER_UA),
            Err(_) => return Err(first_err),
        },
    };

    // Prefer progressive AAC-LC (itag 140 / 139) in fMP4 so seeking works natively.
    if let Some(stream) = YtmClient::pick_aac_stream(&resp, ua) {
        let format = if stream.itag == 139 {
            FORMAT_AAC_LOW
        } else {
            FORMAT_AAC_128
        };
        let probe = fetch_range(
            client.http(),
            &stream.url,
            stream.user_agent,
            0,
            if stream.size > 0 {
                FIRST_CHUNK.min(stream.size) - 1
            } else {
                FIRST_CHUNK - 1
            },
        )
        .await;

        if let Ok(first_bytes) = probe {
            if !first_bytes.is_empty() {
                return download_progressive(
                    client,
                    track_uri,
                    cache,
                    format,
                    &stream.url,
                    stream.user_agent,
                    stream.size,
                    first_bytes,
                    ready,
                )
                .await;
            }
        }
    }

    // Fallback to HLS AAC-LC (itag 234, ADTS frames) when progressive is blocked or missing.
    let hls = client.resolve_hls_audio(&resp).await?;
    download_hls(client, track_uri, cache, &hls.segments, hls.user_agent, ready).await
}

#[allow(clippy::too_many_arguments)]
async fn download_progressive<R: FnOnce(u32, Arc<GrowingAudio>)>(
    client: &YtmClient,
    cache_uri: &str,
    cache: Option<&AudioCache>,
    format: u32,
    url: &str,
    ua: &str,
    total_size: u64,
    first_bytes: Vec<u8>,
    ready: R,
) -> Result<(u32, Arc<GrowingAudio>), SpotifyError> {
    let mut entry = cache.and_then(|c| c.begin_tagged(cache_uri, format, "ytm").ok());
    let audio = match &entry {
        Some(e) => match e.file() {
            Ok(f) => GrowingAudio::in_file(f),
            Err(_) => {
                entry = None;
                GrowingAudio::in_memory()
            }
        },
        None => GrowingAudio::in_memory(),
    };
    audio.push(&first_bytes)?;
    let mut offset = first_bytes.len() as u64;
    ready(format, audio.clone());

    if total_size == 0 || offset < total_size {
        loop {
            let end = if total_size > 0 {
                (offset + RANGE_CHUNK - 1).min(total_size - 1)
            } else {
                offset + RANGE_CHUNK - 1
            };
            match fetch_range(client.http(), url, ua, offset, end).await {
                Ok(chunk) if chunk.is_empty() => break,
                Ok(chunk) => {
                    let n = chunk.len() as u64;
                    if let Err(e) = audio.push(&chunk) {
                        audio.fail(e.to_string());
                        return Err(e.into());
                    }
                    offset += n;
                    if total_size > 0 && offset >= total_size {
                        break;
                    }
                    if total_size == 0 && n < RANGE_CHUNK {
                        break;
                    }
                }
                Err(e) => {
                    audio.fail(e.to_string());
                    return Err(e);
                }
            }
        }
    }

    audio.finish();
    if let Some(entry) = entry {
        let _ = entry.commit();
    }
    Ok((format, audio))
}

async fn download_hls<R: FnOnce(u32, Arc<GrowingAudio>)>(
    client: &YtmClient,
    cache_uri: &str,
    cache: Option<&AudioCache>,
    segments: &[(f64, String)],
    ua: &str,
    ready: R,
) -> Result<(u32, Arc<GrowingAudio>), SpotifyError> {
    let mut entry = cache.and_then(|c| c.begin_tagged(cache_uri, FORMAT_AAC_HLS, "ytm").ok());
    let audio = match &entry {
        Some(e) => match e.file() {
            Ok(f) => GrowingAudio::in_file(f),
            Err(_) => {
                entry = None;
                GrowingAudio::in_memory()
            }
        },
        None => GrowingAudio::in_memory(),
    };

    let mut ready = Some(ready);
    for (_, seg_url) in segments {
        let bytes = fetch_segment(client.http(), seg_url, ua).await;
        match bytes {
            Ok(raw) => {
                let adts = strip_id3_prefix(&raw);
                if !adts.is_empty() {
                    if let Err(e) = audio.push(adts) {
                        audio.fail(e.to_string());
                        return Err(e.into());
                    }
                    if let Some(cb) = ready.take() {
                        cb(FORMAT_AAC_HLS, audio.clone());
                    }
                }
            }
            Err(e) => {
                audio.fail(e.to_string());
                return Err(e);
            }
        }
    }

    if let Some(cb) = ready.take() {
        cb(FORMAT_AAC_HLS, audio.clone());
    }
    audio.finish();
    if let Some(entry) = entry {
        let _ = entry.commit();
    }
    Ok((FORMAT_AAC_HLS, audio))
}

async fn fetch_range(
    http: &reqwest::Client,
    url: &str,
    ua: &str,
    start: u64,
    end: u64,
) -> Result<Vec<u8>, SpotifyError> {
    let mut last_err = None;
    for attempt in 0..3 {
        let res = http
            .get(url)
            .header("User-Agent", ua)
            .header("Range", format!("bytes={start}-{end}"))
            .timeout(Duration::from_secs(20))
            .send()
            .await;
        match res {
            Ok(resp) if resp.status().is_success() || resp.status().as_u16() == 206 => {
                return Ok(resp.bytes().await?.to_vec());
            }
            Ok(resp) => {
                let status = resp.status().as_u16();
                last_err = Some(SpotifyError::Status {
                    status,
                    body: format!("YouTube audio range HTTP {status}"),
                });
                if status == 403 || status == 404 {
                    break;
                }
            }
            Err(e) => last_err = Some(e.into()),
        }
        if attempt < 2 {
            tokio::time::sleep(Duration::from_millis(250 * (attempt + 1) as u64)).await;
        }
    }
    Err(last_err.unwrap_or_else(|| ytm_err("YouTube audio range failed")))
}

async fn fetch_segment(
    http: &reqwest::Client,
    url: &str,
    ua: &str,
) -> Result<Vec<u8>, SpotifyError> {
    let mut last_err = None;
    for attempt in 0..3 {
        let res = http
            .get(url)
            .header("User-Agent", ua)
            .timeout(Duration::from_secs(15))
            .send()
            .await;
        match res {
            Ok(resp) if resp.status().is_success() => {
                return Ok(resp.bytes().await?.to_vec());
            }
            Ok(resp) => {
                let status = resp.status().as_u16();
                last_err = Some(SpotifyError::Status {
                    status,
                    body: format!("YouTube HLS segment HTTP {status}"),
                });
            }
            Err(e) => last_err = Some(e.into()),
        }
        if attempt < 2 {
            tokio::time::sleep(Duration::from_millis(250 * (attempt + 1) as u64)).await;
        }
    }
    Err(last_err.unwrap_or_else(|| ytm_err("YouTube HLS segment failed")))
}

/// Strips a leading ID3v2 tag (used by Apple/YouTube packed-audio HLS segments)
/// so the resulting stream starts cleanly at the first ADTS sync word (`0xFF 0xF_`).
fn strip_id3_prefix(data: &[u8]) -> &[u8] {
    if data.len() < 10 || &data[..3] != b"ID3" {
        return data;
    }
    let size = data[6..10]
        .iter()
        .fold(0usize, |n, &b| (n << 7) | (b & 0x7F) as usize);
    let footer = if data[5] & 0x10 != 0 { 10 } else { 0 };
    let end = (10 + size + footer).min(data.len());
    &data[end..]
}
