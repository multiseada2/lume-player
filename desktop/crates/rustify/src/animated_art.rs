//! Decode animated artwork supplied as an image by the catalog.
use super::*;
use image::{AnimationDecoder, ImageDecoder};
use std::sync::mpsc::{self, Receiver};

struct Frame {
    rgba: Vec<u8>,
    until: f64,
}

#[derive(Default)]
pub struct AnimatedArt {
    uri: String,
    pending: Option<Receiver<Vec<Frame>>>,
    frames: Vec<Frame>,
    texture: Option<ImageId>,
    index: usize,
    elapsed: f64,
}

fn decode(bytes: Vec<u8>) -> Vec<Frame> {
    if bytes.len() > 8 * 1024 * 1024 {
        return Vec::new();
    }
    let Ok(decoder) = image::codecs::webp::WebPDecoder::new(std::io::Cursor::new(bytes)) else {
        return Vec::new();
    };
    let (width, height) = decoder.dimensions();
    if !decoder.has_animation() || width > 1024 || height > 1024 {
        return Vec::new();
    }
    let mut end = 0.;
    let mut frames = Vec::new();
    for frame in decoder.into_frames().take(96) {
        let Ok(frame) = frame else { return Vec::new() };
        let (num, den) = frame.delay().numer_denom_ms();
        end += (f64::from(num) / f64::from(den).max(1.) / 1000.).clamp(1. / 24., 3.);
        let rgba = image::imageops::thumbnail(frame.buffer(), 256, 256);
        let mut square = image::RgbaImage::new(256, 256);
        image::imageops::overlay(
            &mut square,
            &rgba,
            i64::from((256 - rgba.width()) / 2),
            i64::from((256 - rgba.height()) / 2),
        );
        frames.push(Frame {
            rgba: square.into_raw(),
            until: end,
        });
        if end >= 12. {
            break;
        }
    }
    frames
}

impl AnimatedArt {
    pub fn clear(&mut self, ctx: &mut Context) {
        if self.uri.is_empty() {
            return;
        }
        if let Some(texture) = self.texture.take() {
            ctx.remove_image(texture);
        }
        *self = Self::default();
    }

    pub fn draw(
        &mut self,
        ui: &mut Ui,
        area: Rect,
        track: &Track,
        api: &rustify_core::ApiClient,
        playing: bool,
    ) -> bool {
        if track.uri != self.uri {
            self.clear(ui.ctx);
            self.uri.clone_from(&track.uri);
            let Some(url) = track.art.pick(u32::MAX).filter(|source| {
                reqwest::Url::parse(source).is_ok_and(|url| {
                    url.scheme() == "https"
                        && url.port().is_none()
                        && url.username().is_empty()
                        && url.password().is_none()
                        && matches!(
                            url.host_str(),
                            Some(
                                "lh3.googleusercontent.com"
                                    | "yt3.googleusercontent.com"
                                    | "yt3.ggpht.com"
                                    | "i.ytimg.com"
                            )
                        )
                })
            }) else {
                return false;
            };
            let api = api.clone();
            let (tx, rx) = mpsc::channel();
            self.pending = Some(rx);
            tokio::spawn(async move {
                let bytes = if let Some(bytes) = cover_cache::load(&url) {
                    Some(bytes)
                } else {
                    tokio::time::timeout(Duration::from_secs(10), api.get_public_image(&url))
                        .await
                        .ok()
                        .and_then(Result::ok)
                };
                let frames =
                    tokio::task::spawn_blocking(move || bytes.map(decode).unwrap_or_default())
                        .await
                        .unwrap_or_default();
                let _ = tx.send(frames);
            });
        }
        if let Some(rx) = &self.pending {
            match rx.try_recv() {
                Ok(frames) => {
                    self.frames = frames;
                    self.pending = None;
                }
                Err(mpsc::TryRecvError::Disconnected) => self.pending = None,
                Err(mpsc::TryRecvError::Empty) => {
                    ui.ctx.request_repaint_after(Duration::from_millis(100))
                }
            }
        }
        if self.frames.len() < 2 {
            return false;
        }
        if playing {
            self.elapsed =
                (self.elapsed + f64::from(ui.ctx.dt.min(0.1))) % self.frames.last().unwrap().until;
            ui.ctx.request_repaint_after(Duration::from_millis(42));
        }
        let index = self
            .frames
            .partition_point(|frame| frame.until <= self.elapsed);
        if index != self.index || self.texture.is_none() {
            if let Some(texture) = self.texture.take() {
                ui.ctx.remove_image(texture);
            }
            self.texture = Some(ui.ctx.add_image(256, 256, self.frames[index].rgba.clone()));
            self.index = index;
        }
        if let Some(texture) = self.texture {
            ui.painter()
                .image(area, cover_radius(area.width()), texture, UV, Color::WHITE);
        }
        true
    }
}
