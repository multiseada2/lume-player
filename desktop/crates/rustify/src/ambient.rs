//! Bounded backgrounds driven by the local audio spectrum. No device capture.
use super::*;
use rust_glass::paint::{ImageId, Painter};
use rustify_player::Spectrum;

pub const MODES: [AmbientMotion; 11] = [
    AmbientMotion::Still,
    AmbientMotion::LiveSpectrum,
    AmbientMotion::Wave,
    AmbientMotion::Aurora,
    AmbientMotion::Prism,
    AmbientMotion::Caustics,
    AmbientMotion::Nebula,
    AmbientMotion::Resonance,
    AmbientMotion::Silk,
    AmbientMotion::Tides,
    AmbientMotion::Bloom,
];
pub fn names() -> [&'static str; 11] {
    [
        tr("Still"),
        tr("Live spectrum"),
        tr("Wave"),
        tr("Aurora"),
        tr("Prism"),
        tr("Caustics"),
        tr("Nebula"),
        tr("Resonance"),
        tr("Silk"),
        tr("Tides"),
        tr("Bloom"),
    ]
}
#[derive(Default)]
pub struct AmbientState {
    seconds: f32,
    track: String,
    mode: usize,
    spectrum: Option<Spectrum>,
    levels: [f32; 3],
    sampled: f64,
    bass_average: f32,
    beat: f32,
}
pub enum Layer {
    Glow(Rect, Color),
    Line(Vec2, Vec2, f32, Color),
}
pub fn paint(p: &mut Painter<'_>, scene: &[Layer], glow: ImageId, opacity: f32) {
    for layer in scene {
        match *layer {
            Layer::Glow(rect, color) => p.image(rect, 0., glow, UV, color.fade(opacity)),
            Layer::Line(a, b, width, color) => p.line(a, b, width, color.fade(opacity)),
        }
    }
}
fn next_mode(previous: usize, seed: u64) -> usize {
    let candidate = 1 + seed as usize % (MODES.len() - 1);
    if candidate == previous {
        1 + candidate % (MODES.len() - 1)
    } else {
        candidate
    }
}
impl Desk {
    pub fn ambient_scene(&mut self, ctx: &mut Context, area: Rect) -> Vec<Layer> {
        if self.extra.plain {
            return Vec::new();
        }
        let a = if self.is_ytm() {
            &self.local
        } else {
            &self.audio
        };
        let track = a.now_playing.as_ref().map(|t| t.uri.as_str()).unwrap_or("");
        let remote = self.remote_target().is_some();
        let state = &mut self.v.ambient;
        if state.track != track {
            state.track = track.into();
            let seed = track
                .bytes()
                .fold(ctx.frame, |s, b| s.wrapping_mul(31).wrapping_add(b as u64));
            state.mode = next_mode(state.mode, seed);
            // Preserve the phase through track changes while the artwork tint blends.
            state.levels = [0.; 3];
            state.bass_average = 0.;
            state.beat = 0.;
        }
        let mode = if self.extra.reduce || ctx.theme.reduce_motion || self.extra.eco {
            AmbientMotion::Still
        } else if self.extra.ambient_random {
            MODES[state.mode]
        } else {
            self.extra.ambient_motion
        };
        let live = self.local.is_playing() && !remote;
        let moving = mode != AmbientMotion::Still && live;
        if moving && ctx.time - state.sampled >= 0.033 {
            let mut sample = [0.; 3];
            state.spectrum.get_or_insert_with(Default::default).read(
                self.player.equalizer(),
                &[30., 250., 4000., 16000.],
                &mut sample,
            );
            for (level, value) in state.levels.iter_mut().zip(sample) {
                *level += (value.clamp(0., 1.) - *level) * 0.18;
            }
            let bass = state.levels[0];
            if bass > state.bass_average * 1.18 + 0.04 {
                state.beat = 1.;
            }
            state.bass_average += (bass - state.bass_average) * 0.04;
            state.sampled = ctx.time;
        }
        if moving {
            state.beat = (state.beat - ctx.dt * 3.).max(0.);
            let energy = state.levels.iter().sum::<f32>() / 3.;
            state.seconds += ctx.dt.min(1. / 24.)
                * (0.32 + 0.68 * energy)
                * [0.35, 0.65, 1.][self.extra.ambient_speed.min(2) as usize];
            ctx.request_repaint_after(Duration::from_millis(33));
        }
        let state = &self.v.ambient;
        scene(
            if live {
                mode.migrated()
            } else {
                AmbientMotion::Still
            },
            area,
            state.seconds,
            accent_color(),
            self.extra.ambient_intensity,
            self.extra.ambient_quality,
            if live {
                [
                    (state.levels[0] + state.beat * 0.2).min(1.),
                    state.levels[1],
                    state.levels[2],
                ]
            } else {
                [0.; 3]
            },
        )
    }
}
fn scene(
    mode: AmbientMotion,
    area: Rect,
    time: f32,
    color: Color,
    intensity: u8,
    quality: u8,
    levels: [f32; 3],
) -> Vec<Layer> {
    let mut out = Vec::with_capacity(96);
    let energy = levels.iter().sum::<f32>() / 3.;
    let gain = [0.14, 0.25, 0.38][intensity.min(2) as usize]
        * if mode == AmbientMotion::Still {
            1.
        } else {
            0.3 + energy
        };
    let (h, s, v) = color.to_hsv();
    let colors = [
        color,
        Color::from_hsv((h + 0.045) % 1., s, v),
        Color::from_hsv((h + 0.93) % 1., s, v),
    ];
    let point = |x, y| area.min + vec2(x * area.width(), y * area.height());
    let mut glow = |x, y, w, h, c: Color, alpha| {
        out.push(Layer::Glow(
            Rect::from_center_size(point(x, y), vec2(w * area.width(), h * area.height())),
            c.fade(gain * alpha),
        ))
    };
    match mode {
        AmbientMotion::Still => glow(0.6, 0.3, 1.4, 1.4, color, 0.8),
        AmbientMotion::Drift => glow(0.5 + time.sin() * 0.35, 0.3, 1.1, 1.3, color, 1.),
        AmbientMotion::Pulse => {
            let wave = (time * 1.3).sin() * 0.1;
            glow(0.5, 0.3, 1.2 + wave, 1.2 + wave, color, 0.8 + wave);
        }
        AmbientMotion::Orbit => glow(
            0.5 + time.cos() * 0.3,
            0.5 + time.sin() * 0.3,
            0.9,
            1.1,
            color,
            1.,
        ),
        AmbientMotion::Wave | AmbientMotion::Aurora => {
            let aurora = mode == AmbientMotion::Aurora;
            let segments = 20 + usize::from(quality.min(2)) * 8;
            for (band, tint) in colors.iter().copied().enumerate() {
                let frequency = 5. + band as f32 * 1.4;
                let amplitude = 0.045 + levels[band] * 0.14;
                let center = if aurora { 0.24 } else { 0.68 } + band as f32 * 0.095;
                let height = |x: f32| {
                    center
                        + amplitude
                            * ((x * frequency + time * 0.8 + band as f32).sin()
                                + 0.35 * (x * 13. - time * 0.48).sin())
                };
                for i in 0..segments {
                    let from = i as f32 / segments as f32;
                    let to = (i + 1) as f32 / segments as f32;
                    out.push(Layer::Line(
                        point(from, height(from)),
                        point(to, height(to)),
                        1. + levels[2] * 4. + if aurora { 2. } else { 0. },
                        tint.fade(gain * (0.34 + levels[band] * 0.5)),
                    ));
                }
                if aurora {
                    for i in 0..5 {
                        let x = i as f32 * 0.25;
                        out.push(Layer::Glow(
                            Rect::from_center_size(
                                point(x, height(x)),
                                vec2(
                                    area.width() * 0.45,
                                    area.height() * (0.21 + levels[band] * 0.12),
                                ),
                            ),
                            tint.fade(gain * 0.55),
                        ));
                    }
                }
            }
        }
        AmbientMotion::Silk => {
            // Overlapping, slowly folding satin bands.
            let count = 8 + usize::from(quality.min(2)) * 4;
            for (band, tint) in colors.into_iter().enumerate() {
                let phase = time * 0.74 + band as f32 * 1.7;
                for i in 0..=count {
                    let x = i as f32 / count as f32;
                    let y =
                        0.48 + 0.25 * (x * 4.6 + phase).sin() + 0.09 * (x * 8. - time * 0.43).cos();
                    glow(
                        x,
                        y,
                        3.8 / count as f32,
                        0.54 + 0.24 * (phase + x * 5.).cos(),
                        tint,
                        0.74,
                    );
                }
            }
        }
        AmbientMotion::Tides => {
            // Broad washes rise from opposite edges with independent periods.
            for (i, tint) in colors.into_iter().enumerate() {
                let t = time * (0.34 + i as f32 * 0.13) + i as f32 * 2.1;
                let swell = 0.25 * t.sin();
                glow(0.5 + 0.44 * t.cos(), 0.1 + swell, 1.6, 1.2, tint, 1.05);
                glow(
                    0.5 - 0.44 * t.cos(),
                    0.9 - swell,
                    1.25,
                    1.3,
                    colors[(i + 1) % 3],
                    1.15,
                );
            }
        }
        AmbientMotion::Bloom => {
            let count = 5 + usize::from(quality.min(2)) * 2;
            for i in 0..count {
                let theta = time * 0.32 + std::f32::consts::TAU * i as f32 / count as f32;
                let radius = 0.28 + 0.11 * (time * 0.72 + theta * 3.).sin();
                glow(
                    0.58 + theta.cos() * radius,
                    0.49 + theta.sin() * radius,
                    0.52,
                    0.7,
                    colors[i % 3],
                    0.94,
                );
            }
            glow(0.58, 0.49, 0.62, 0.85, color, 0.55 + levels[0]);
        }
        AmbientMotion::Nebula => {
            for i in 0..(9 + quality.min(2) * 3) {
                let n = i as f32;
                let phase = n * 2.39996 + time * 0.26;
                let radius = 0.17 + (n * 0.71).sin().abs() * 0.38;
                glow(
                    0.65 + phase.cos() * radius,
                    0.54 + phase.sin() * radius * 0.68,
                    0.23 + levels[i as usize % 3] * 0.26,
                    0.32 + levels[0] * 0.20,
                    colors[i as usize % 3],
                    0.44,
                );
            }
        }
        AmbientMotion::Caustics => {
            let facets = 12 + usize::from(quality.min(2)) * 4;
            for band in 0..4 {
                let b = band as f32;
                let field = |x: f32| {
                    let phase = x * 11. + b * 1.9 + time * 0.55;
                    point(x, 0.2 + b * 0.19 + phase.cos() * (0.07 + levels[1] * 0.12))
                };
                for i in 0..facets {
                    let x = i as f32 / facets as f32;
                    let y = (i + 1) as f32 / facets as f32;
                    let a = field(x);
                    let b = field(y);
                    let shimmer = (x * 16. - time * 0.8 + band as f32).sin().abs();
                    out.push(Layer::Line(
                        a,
                        b,
                        1. + levels[2] * 4.,
                        colors[band % 3].fade(gain * (0.24 + shimmer * 0.58)),
                    ));
                }
            }
        }
        AmbientMotion::Resonance => {
            let center = point(0.68, 0.56);
            let scale = area.width().min(area.height());
            let segments = 24 + usize::from(quality.min(2)) * 8;
            for ring in 0..4 {
                let n = ring as f32;
                let ring_point = |angle: f32| {
                    let radius = 0.12
                        + n * 0.066
                        + levels[0] * 0.11
                        + (angle * 5. - time * 1.2 + n).sin() * levels[1] * 0.022;
                    center + vec2(angle.cos(), angle.sin() * 0.73) * (scale * radius)
                };
                for i in 0..segments {
                    let angle = std::f32::consts::TAU * i as f32 / segments as f32;
                    let next = std::f32::consts::TAU * (i + 1) as f32 / segments as f32;
                    out.push(Layer::Line(
                        ring_point(angle),
                        ring_point(next),
                        1. + levels[2] * 3.,
                        colors[ring % 3].fade(gain * (0.48 + 0.35 * (angle + time).sin())),
                    ));
                }
            }
        }
        AmbientMotion::LiquidInk => {
            for i in 0..(2 + quality.min(2)) {
                let n = i as f32;
                glow(
                    0.5 + (time * 0.35 + n * 2.).cos() * 0.32,
                    0.5 + (time * 0.28 + n * 1.6).sin() * 0.3,
                    0.6 + (time * 0.3 + n).sin() * 0.12,
                    0.8,
                    colors[i as usize % 3],
                    0.85,
                );
            }
        }
        AmbientMotion::Constellation => {
            for i in 0..(12 + quality.min(2) * 8) {
                let n = i as f32;
                let depth = 0.4 + (n * 2.7).sin().abs() * 0.6;
                glow(
                    (n * 0.618 + time * 0.003 * depth).fract(),
                    (n * 0.414 + time * 0.002 * depth).fract(),
                    0.008 + depth * 0.012,
                    0.015 + depth * 0.02,
                    colors[i as usize % 3],
                    1.5,
                );
            }
        }
        AmbientMotion::Prism => {
            for i in 0..(3 + quality.min(2)) {
                let n = i as f32;
                let x = 0.06 + (time * 0.1 + n).sin() * 0.04;
                out.push(Layer::Line(
                    point(x, 0.),
                    point(x + 0.18, 1.),
                    2. + n + levels[1] * 4.,
                    colors[i as usize % 3].fade(gain * 0.5),
                ));
                out.push(Layer::Line(
                    point(1. - x, 0.),
                    point(0.8 - x, 1.),
                    1. + n,
                    colors[i as usize % 3].fade(gain * 0.5),
                ));
            }
        }
        AmbientMotion::Vinyl => {
            let center = point(0.75, 0.55);
            let unit = area.width().min(area.height());
            for ring in 0..(4 + quality.min(2) * 2) {
                let radius = unit * (0.17 + ring as f32 * 0.025);
                for segment in 0..24 {
                    let angle = segment as f32 * std::f32::consts::TAU / 32. + time * 0.08;
                    let p = |a: f32| center + vec2(a.cos(), a.sin()) * radius;
                    out.push(Layer::Line(
                        p(angle),
                        p(angle + 0.17),
                        1.,
                        color.fade(gain * 0.45),
                    ));
                }
            }
        }
        AmbientMotion::LiveSpectrum => {
            for band in 0..3 {
                let amp = 0.025 + levels[band].clamp(0., 1.) * 0.12;
                for i in 0..32 {
                    let x = i as f32 / 32.;
                    let y = |x: f32| {
                        0.62 + band as f32 * 0.05 + (x * 7. + time + band as f32).sin() * amp
                    };
                    out.push(Layer::Line(
                        point(x, y(x)),
                        point(x + 1. / 32., y(x + 1. / 32.)),
                        1.5 + levels[2] * 2.,
                        colors[band].fade(gain),
                    ));
                }
            }
        }
    }
    out
}
pub fn previews(desk: &mut Desk, ui: &mut Ui) {
    let names = names();
    for (index, mode) in MODES.iter().copied().enumerate() {
        let a = row(ui, 42.);
        if !a.intersects(&ui.clip) {
            continue;
        }
        let (response, _) = hit(ui, ("ambient-preview", index), a, names[index]);
        let active = (response.hovered || response.focused)
            && !ui.ctx.theme.reduce_motion
            && !desk.extra.reduce
            && !desk.extra.eco;
        let time = if active { ui.ctx.time as f32 * 0.4 } else { 1. };
        if active {
            ui.ctx.request_repaint_after(Duration::from_millis(33));
        }
        let thumb = sub(a, 0., 2., 80., 36.);
        ui.painter().fill(thumb, 6., Color::hex(0x16151c));
        // Thumbnails use vector strokes and tiny points; no extra textures or tasks.
        let shapes = scene(mode, thumb, time, accent_color(), 2, 0, [0.2; 3]);
        for shape in shapes {
            match shape {
                Layer::Line(a, b, w, c) => ui.painter().line(a, b, w.min(1.), c),
                Layer::Glow(rect, c) => ui.painter().fill(
                    Rect::from_center_size(rect.center(), rect.size() * 0.15),
                    Corner::Capsule,
                    c,
                ),
            }
        }
        let button = sub(a, 90., 2., (a.width() - 90.).max(20.), 36.);
        if pill(
            ui,
            ("ambient-select", index),
            button,
            names[index],
            None,
            desk.extra.ambient_motion == mode,
        ) || response.clicked()
        {
            desk.extra.ambient_motion = mode;
            desk.extra.ambient_random = false;
            desk.save();
        }
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn random_never_repeats_and_stays_in_bounds() {
        for previous in 0..MODES.len() {
            for seed in 0..100 {
                let next = next_mode(previous, seed);
                assert_ne!(next, previous);
                assert!(next > 0 && next < MODES.len());
            }
        }
    }
    #[test]
    fn fluid_modes_move_even_during_quiet_passages() {
        let area = Rect::from_min_size(vec2(0., 0.), vec2(800., 600.));
        for mode in [
            AmbientMotion::Silk,
            AmbientMotion::Tides,
            AmbientMotion::Bloom,
        ] {
            assert_eq!(mode.migrated(), mode);
            let positions = |time| {
                scene(mode, area, time, Color::WHITE, 1, 1, [0.; 3])
                    .into_iter()
                    .map(|layer| match layer {
                        Layer::Glow(r, _) => r.center().x + r.center().y,
                        _ => panic!("expected a soft gradient"),
                    })
                    .collect::<Vec<_>>()
            };
            assert_ne!(positions(0.), positions(1.));
        }
    }
    #[test]
    fn scenes_are_bounded_at_all_qualities() {
        for mode in MODES {
            for quality in 0..=2 {
                let layers = scene(
                    mode,
                    Rect::from_min_size(vec2(0., 0.), vec2(800., 600.)),
                    500.,
                    Color::WHITE,
                    2,
                    quality,
                    [1.; 3],
                );
                assert!(!layers.is_empty());
                assert!(layers.len() <= 192);
            }
        }
    }
}
