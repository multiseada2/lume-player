//! Public, video-only editorial artwork for a matching album.
use reqwest::Url;
use serde_json::Value;
use std::time::Duration;

const MAX_VIDEO: usize = 8 * 1024 * 1024;

fn host(url: &Url, expected: &str) -> bool {
    url.scheme() == "https"
        && url.host_str() == Some(expected)
        && url.port().is_none()
        && url.username().is_empty()
        && url.password().is_none()
}

async fn bytes(
    http: &reqwest::Client,
    url: Url,
    max: usize,
    end: Option<usize>,
) -> Option<Vec<u8>> {
    let mut request = http.get(url);
    if let Some(end) = end {
        request = request.header(reqwest::header::RANGE, format!("bytes=0-{}", end - 1));
    }
    let mut response = request.send().await.ok()?.error_for_status().ok()?;
    if end.is_some() && response.status() != reqwest::StatusCode::PARTIAL_CONTENT {
        return None;
    }
    if response
        .content_length()
        .is_some_and(|length| length > max as u64)
    {
        return None;
    }
    let mut data = Vec::new();
    while let Some(chunk) = response.chunk().await.ok()? {
        if chunk.len() > max.saturating_sub(data.len()) {
            return None;
        }
        data.extend_from_slice(&chunk);
    }
    if end.is_some_and(|length| data.len() != length) {
        return None;
    }
    Some(data)
}

async fn string(http: &reqwest::Client, url: Url, max: usize) -> Option<String> {
    String::from_utf8(bytes(http, url, max, None).await?).ok()
}

fn name(value: &str) -> String {
    value
        .to_lowercase()
        .chars()
        .filter(|c| c.is_alphanumeric())
        .collect()
}

fn album_motion(html: &str) -> Option<Url> {
    let (_, rest) = html.split_once("id=\"serialized-server-data\"")?;
    let (_, content) = rest.split_once('>')?;
    let data: Value = serde_json::from_str(content.split_once("</script>")?.0).ok()?;
    let items = data
        .pointer("/data/0/data/sections")?
        .as_array()?
        .iter()
        .filter_map(|section| section["items"].as_array())
        .flatten();
    items
        .filter_map(|item| {
            let artwork = &item["videoArtwork"]["dictionary"];
            let value = ["motionDetailSquare", "motionSquareVideo1x1"]
                .iter()
                .find_map(|key| artwork[*key]["video"].as_str())?;
            Url::parse(value).ok()
        })
        .find(|url| host(url, "mvod.itunes.apple.com") && url.path().ends_with(".m3u8"))
}

fn variant(master: &str, base: &Url) -> Option<Url> {
    if master
        .lines()
        .any(|line| line.starts_with("#EXT-X-SESSION-KEY") || line.contains("TYPE=AUDIO"))
    {
        return None;
    }
    let lines: Vec<_> = master.lines().collect();
    lines
        .windows(2)
        .filter_map(|pair| {
            let attributes = pair[0].strip_prefix("#EXT-X-STREAM-INF:")?;
            let codec = attributes.split_once("CODECS=\"")?.1.split_once('"')?.0;
            if !codec.starts_with("avc1.") || codec.contains(',') || attributes.contains(",AUDIO=")
            {
                return None;
            }
            let width = attributes
                .split_once("RESOLUTION=")?
                .1
                .split_once('x')?
                .0
                .parse::<u32>()
                .ok()?;
            if !(192..=1024).contains(&width) {
                return None;
            }
            let url = base.join(pair[1].trim()).ok()?;
            (host(&url, "mvod.itunes.apple.com") && url.path().ends_with(".m3u8"))
                .then_some((width.abs_diff(480), url))
        })
        .min_by_key(|(distance, _)| *distance)
        .map(|(_, url)| url)
}

// Read just an initial contiguous fMP4 portion of a verified video-only variant.
fn video_prefix(manifest: &str, base: &Url) -> Option<(Url, usize)> {
    if !manifest.starts_with("#EXTM3U")
        || manifest
            .lines()
            .any(|line| line.starts_with("#EXT-X-KEY") || line.starts_with("#EXT-X-SESSION-KEY"))
    {
        return None;
    }
    let map = manifest
        .lines()
        .find_map(|line| line.strip_prefix("#EXT-X-MAP:"))?;
    let quoted = |text: &str, key: &str| -> Option<String> {
        text.split_once(key)?
            .1
            .split_once('"')
            .map(|(value, _)| value.to_owned())
    };
    let url = base.join(&quoted(map, "URI=\"")?).ok()?;
    if !host(&url, "mvod.itunes.apple.com") || !url.path().ends_with(".mp4") {
        return None;
    }
    let range = quoted(map, "BYTERANGE=\"")?;
    let (length, offset) = range.split_once('@')?;
    let mut end = length.parse::<usize>().ok()?;
    if offset != "0" || end == 0 || end > MAX_VIDEO {
        return None;
    }
    let mut next = None;
    let mut duration = 0.;
    let mut segments = 0;
    for line in manifest.lines().map(str::trim) {
        if let Some(value) = line.strip_prefix("#EXTINF:") {
            let length: f64 = value.split(',').next()?.parse().ok()?;
            if !length.is_finite() || !(0.01..=30.).contains(&length) {
                return None;
            }
            duration += length;
        } else if let Some(range) = line.strip_prefix("#EXT-X-BYTERANGE:") {
            let (length, offset) = range.split_once('@')?;
            let offset: usize = offset.parse().ok()?;
            if offset != end {
                break;
            }
            next = Some(offset.checked_add(length.parse().ok()?)?);
        } else if !line.is_empty() && !line.starts_with('#') {
            if base.join(line).ok()? != url {
                return None;
            }
            let limit = next.take()?;
            if limit <= end || limit > MAX_VIDEO {
                break;
            }
            end = limit;
            segments += 1;
            if duration >= 6. || segments >= 6 {
                break;
            }
        }
    }
    (segments > 0).then_some((url, end))
}

pub async fn album_art(album: &str, artist: &str) -> Option<Vec<u8>> {
    let album_key = name(album);
    let artist_key = name(artist);
    if album_key.is_empty() || artist_key.is_empty() {
        return None;
    }
    let http = reqwest::Client::builder()
        .timeout(Duration::from_secs(5))
        .redirect(reqwest::redirect::Policy::none())
        .user_agent("Lume Desktop")
        .build()
        .ok()?;
    let mut query = Url::parse("https://itunes.apple.com/search").ok()?;
    query
        .query_pairs_mut()
        .append_pair("term", &format!("{artist} {album}"))
        .append_pair("entity", "album")
        .append_pair("country", "us")
        .append_pair("limit", "10");
    let results: Value = serde_json::from_str(&string(&http, query, 256 * 1024).await?).ok()?;
    let mut matches = results["results"].as_array()?.iter().filter_map(|row| {
        (name(row["collectionName"].as_str()?) == album_key
            && name(row["artistName"].as_str()?) == artist_key)
            .then_some(row["collectionViewUrl"].as_str()?)
            .and_then(|raw| Url::parse(raw).ok())
            .filter(|url| host(url, "music.apple.com") && url.path().contains("/album/"))
    });
    let page = matches.next()?;
    let html = string(&http, page, 3 * 1024 * 1024).await?;
    let master_url = album_motion(&html)?;
    let media_url = variant(
        &string(&http, master_url.clone(), 128 * 1024).await?,
        &master_url,
    )?;
    let (url, end) = video_prefix(
        &string(&http, media_url.clone(), 128 * 1024).await?,
        &media_url,
    )?;
    bytes(&http, url, end, Some(end)).await
}

#[test]
fn motion_prefix_requires_unencrypted_contiguous_video() {
    let base = Url::parse("https://mvod.itunes.apple.com/art/master.m3u8").unwrap();
    let master = "#EXTM3U\n#EXT-X-STREAM-INF:CODECS=\"avc1.100,mp4a.40.2\",RESOLUTION=480x480\nsound.m3u8\n#EXT-X-STREAM-INF:CODECS=\"avc1.100\",RESOLUTION=480x480\nsilent.m3u8\n";
    let media = variant(master, &base).unwrap();
    assert!(media.path().ends_with("silent.m3u8"));
    let media_manifest = "#EXTM3U\n#EXT-X-MAP:URI=\"art.mp4\",BYTERANGE=\"100@0\"\n#EXTINF:4,\n#EXT-X-BYTERANGE:400@100\nart.mp4\n#EXTINF:4,\n#EXT-X-BYTERANGE:500@500\nart.mp4";
    assert_eq!(video_prefix(media_manifest, &media).unwrap().1, 1000);
    assert!(video_prefix(
        &format!("{media_manifest}\n#EXT-X-KEY:METHOD=AES-128"),
        &media
    )
    .is_none());
    assert!(video_prefix(&media_manifest.replace("400@100", "400@50"), &media).is_none());
}
