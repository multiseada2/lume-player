//! Local output effects. The decoder and queue keep source-time positions.
use serde::{Deserialize, Serialize};
use std::sync::{
    atomic::{AtomicBool, AtomicU64, Ordering},
    Arc, Mutex,
};
#[derive(Clone, Copy, Debug, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct PlaybackEffects {
    pub speed: f32,
    pub pitch: f32,
    pub reverb: f32,
    pub spatial: f32,
}
impl Default for PlaybackEffects {
    fn default() -> Self {
        Self {
            speed: 1.,
            pitch: 1.,
            reverb: 0.,
            spatial: 0.,
        }
    }
}
impl PlaybackEffects {
    pub fn sanitized(self) -> Self {
        let rate = |v: f32| if v.is_finite() { v.clamp(0.5, 2.) } else { 1. };
        Self {
            speed: rate(self.speed),
            pitch: rate(self.pitch),
            spatial: if self.spatial.is_finite() {
                self.spatial.clamp(0., 1.)
            } else {
                0.
            },
            reverb: if self.reverb.is_finite() {
                self.reverb.clamp(0., 1.)
            } else {
                0.
            },
        }
    }
}
#[derive(Debug)]
pub struct EffectsControl {
    params: Mutex<PlaybackEffects>,
    revision: AtomicU64,
    playing: AtomicBool,
    pub(crate) completed: AtomicBool,
}
impl Default for EffectsControl {
    fn default() -> Self {
        Self {
            params: Mutex::new(Default::default()),
            revision: AtomicU64::new(0),
            playing: AtomicBool::new(true),
            completed: AtomicBool::new(true),
        }
    }
}
impl EffectsControl {
    pub fn set(&self, p: PlaybackEffects) {
        *self.params.lock().unwrap_or_else(|e| e.into_inner()) = p.sanitized();
    }
    pub fn reset(&self, playing: Option<bool>) {
        if let Some(p) = playing {
            self.playing.store(p, Ordering::Relaxed);
        }
        self.revision.fetch_add(1, Ordering::Release);
    }
}
pub(crate) fn wrap(
    rate: u32,
    channels: usize,
    control: Arc<crate::eq::EqShared>,
    source_finished: Arc<AtomicBool>,
    mut input: impl FnMut(&mut [f32]) + Send + 'static,
) -> impl FnMut(&mut [f32]) + Send + 'static {
    let mut engine = soundtouch::SoundTouch::new();
    engine.set_sample_rate(rate).set_channels(channels as u32);
    let mut scratch = vec![0.; 512 * channels];
    let mut delays: Vec<Vec<f32>> = (0..channels * 3)
        .map(|i| vec![0.; (rate as f32 * [0.0297, 0.0371, 0.0411][i % 3]) as usize + 1])
        .collect();
    let mut cursor = vec![0; channels * 3];
    let mut revision = 0;
    let mut params = PlaybackEffects::default();
    let mut wet = 0f32;
    let mut spatial = 0f32;
    let mut phase = 0f32;
    let mut flushed = false;
    // Reserve engine buffers off the device callback.
    for _ in 0..32 {
        engine.put_samples(&scratch, 512);
    }
    engine.clear();
    move |output| {
        let version = control.effects.revision.load(Ordering::Acquire);
        if version != revision {
            engine.clear();
            flushed = false;
            for d in &mut delays {
                d.fill(0.);
            }
            wet = 0.;
            revision = version;
        }
        if let Ok(p) = control.effects.params.try_lock() {
            params = *p;
        }
        if !control.effects.playing.load(Ordering::Relaxed) {
            input(output);
            return;
        }
        let transform = (params.speed - 1.).abs() > 0.001 || (params.pitch - 1.).abs() > 0.001;
        if transform {
            control.effects.completed.store(false, Ordering::Release);
            if !source_finished.load(Ordering::Acquire) {
                flushed = false;
            }
            engine
                .set_tempo(params.speed as f64)
                .set_pitch(params.pitch as f64);
            let mut done = 0;
            let mut attempts = 0;
            while done < output.len() && attempts < 32 {
                let frames = (output.len() - done) / channels;
                let got = engine.receive_samples(&mut output[done..], frames) * channels;
                done += got;
                if done < output.len() {
                    if source_finished.load(Ordering::Acquire) {
                        if flushed {
                            break;
                        }
                        engine.flush();
                        flushed = true;
                    } else {
                        input(&mut scratch);
                        engine.put_samples(&scratch, 512);
                    }
                    attempts += 1;
                }
            }
            output[done..].fill(0.);
            if flushed && engine.num_samples() == 0 {
                control.effects.completed.store(true, Ordering::Release);
            }
        } else {
            engine.clear();
            input(output);
            control.effects.completed.store(true, Ordering::Release);
        }
        if params.reverb == 0.
            && wet == 0.
            && (channels != 2 || (params.spatial == 0. && spatial == 0.))
        {
            return;
        }
        for frame in output.chunks_exact_mut(channels) {
            wet += (params.reverb - wet) * 0.001;
            if params.reverb == 0. && wet < 0.00001 {
                wet = 0.;
            }
            if channels == 2 && (params.spatial > 0. || spatial > 0.) {
                spatial += (params.spatial - spatial) * 0.001;
                if spatial < 0.00001 && params.spatial == 0. {
                    spatial = 0.;
                }
                phase =
                    (phase + std::f32::consts::TAU / (rate as f32 * 7.)) % std::f32::consts::TAU;
                let pan = phase.sin() * spatial * 0.85;
                frame[0] *= (1. - pan.max(0.)).sqrt();
                frame[1] *= (1. + pan.min(0.)).sqrt();
            }
            for (c, sample) in frame.iter_mut().enumerate() {
                if wet == 0. {
                    continue;
                }
                let dry = *sample;
                let mut tail = 0.;
                for i in 0..3 {
                    let n = c * 3 + i;
                    let pos = cursor[n];
                    let past = delays[n][pos];
                    delays[n][pos] = dry + past * 0.7;
                    cursor[n] = (pos + 1) % delays[n].len();
                    tail += past / 3.;
                }
                *sample = (dry + tail * wet * 0.45).clamp(-1., 1.);
            }
        }
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn rates_are_bounded_and_original_is_transparent() {
        assert_eq!(
            PlaybackEffects {
                speed: f32::NAN,
                pitch: 9.,
                reverb: -1.,
                spatial: 9.
            }
            .sanitized(),
            PlaybackEffects {
                speed: 1.,
                pitch: 2.,
                reverb: 0.,
                spatial: 1.
            }
        );
        let eq = Arc::new(crate::eq::EqShared::new());
        let mut process = wrap(48000, 2, eq, Arc::new(AtomicBool::new(false)), |out| {
            out.fill(0.25)
        });
        let mut out = [0.; 128];
        process(&mut out);
        assert!(out.iter().all(|x| *x == 0.25));
    }
    #[test]
    fn independent_tempo_preserves_pitch_and_pause_resets_pending_audio() {
        let eq = Arc::new(crate::eq::EqShared::new());
        eq.effects.set(PlaybackEffects {
            speed: 1.25,
            pitch: 1.,
            reverb: 0.,
            spatial: 0.,
        });
        let consumed = Arc::new(std::sync::atomic::AtomicUsize::new(0));
        let count = consumed.clone();
        let mut frame = 0.;
        let mut process = wrap(
            48000,
            1,
            eq.clone(),
            Arc::new(AtomicBool::new(false)),
            move |out| {
                count.fetch_add(out.len(), Ordering::Relaxed);
                for x in out {
                    *x = (frame * std::f32::consts::TAU * 440. / 48000.).sin() * 0.2;
                    frame += 1.;
                }
            },
        );
        let mut signal = vec![];
        for _ in 0..100 {
            let mut chunk = [0.; 512];
            process(&mut chunk);
            signal.extend(chunk);
        }
        let ratio = consumed.load(Ordering::Relaxed) as f32 / signal.len() as f32;
        assert!((1.1..1.5).contains(&ratio), "tempo consumption {ratio}");
        let heard = &signal[10000..];
        let crossings = heard.windows(2).filter(|p| p[0] <= 0. && p[1] > 0.).count() as f32;
        let frequency = crossings * 48000. / heard.len() as f32;
        assert!((frequency - 440.).abs() < 8., "{frequency}");
        eq.effects.reset(Some(false));
        let mut out = [0.; 512];
        process(&mut out);
        assert!(out.iter().all(|x| x.is_finite()));
    }
    #[test]
    fn end_of_track_drains_the_effect_before_advancing() {
        let eq = Arc::new(crate::eq::EqShared::new());
        eq.effects.set(PlaybackEffects {
            speed: 0.85,
            pitch: 1.,
            reverb: 0.,
            spatial: 0.,
        });
        let finished = Arc::new(AtomicBool::new(false));
        let end = finished.clone();
        let mut count = 0;
        let mut process = wrap(48000, 1, eq.clone(), finished.clone(), move |out| {
            for x in out {
                *x = if count < 5000 { 0.15 } else { 0. };
                count += 1;
            }
            if count >= 5000 {
                end.store(true, Ordering::Release);
            }
        });
        let mut samples = Vec::new();
        for _ in 0..100 {
            let mut output = [0.; 512];
            process(&mut output);
            samples.extend(output);
            if finished.load(Ordering::Acquire) && eq.effects.completed.load(Ordering::Acquire) {
                break;
            }
        }
        assert!(eq.effects.completed.load(Ordering::Acquire));
        assert!(samples.iter().rposition(|x| x.abs() > 0.01).unwrap() > 5000);
    }
}
