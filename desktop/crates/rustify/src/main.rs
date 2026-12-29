#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]
mod artist_modal;
#[cfg(windows)]
mod autostart;
mod chrome;
mod connect;
mod cover_cache;
mod credits;
mod css;
mod debug_info;
mod dj;
mod equalizer;
mod hotkeys;
mod i18n;
mod instance;
#[cfg(feature = "lab")]
mod lab;
mod media;
mod mini;
mod mixer;
mod mix_ui;
mod model;
mod stage;
mod sung;
mod verse;
use rust_glass::winit::window::{Fullscreen, Window};
#[cfg(any(not(windows), test))]
mod canvas_codec;
mod changes;
mod library;
mod menus;
mod native;
mod offline;
mod local_export;
mod pages;
mod playback;
mod proxy;
mod session;
#[cfg(windows)]
mod setup;
mod shell;
mod ambient;
#[cfg(any(windows, test))]
mod apple_motion;
mod clip_sync;
mod animated_art;
mod sidebar;
mod skin;
#[cfg(test)]
mod smoke;
mod spotify;
mod tray;
mod ui_kit;
mod updater;
mod worker;
mod youtube_login;
mod installer_payload;

use i18n::{format_count, format_duration_long, label, subtitle, tf, tr};
use model::*;
use rust_glass::{context::HostCommand, input::Key, prelude::*};
use rustify_core::{
    actions, canvas,
    catalog::*,
    discord,
    downloads::{canonical_uri, OfflineKind, OfflineManifest, OfflinePlaylist},
    local_files, login, lyrics,
    podcast::{self, ShowPage},
    user_data::{self, Preferences},
    ApiClient, AudioCache, AuthSession, Pathfinder, SpClient, SpotifyError,
};
use rustify_player::{Player, PlayerCommand, PlayerState, RepeatMode, EQ_BANDS, EQ_MAX_DB};
use std::{
    collections::{HashMap, HashSet},
    path::PathBuf,
    sync::{mpsc, Arc},
    time::{Duration, Instant},
};
use ui_kit::*;
use worker::{DownloadOutcome, Event, Jobs};

enum Auth {
    Checking,
    Start(&'static str),
    Waiting {
        code: String,
        url: String,
        base: String,
        end: Instant,
    },
    Ready(AuthSession),
    Approved(login::StoredSession),
}
#[derive(Clone, Copy, Default)]
enum WindowPhase {
    #[default]
    Start,
    Opening(f64),
    Ready,
    Confirm,
    Closing(f64),
    Quit,
}

const WINDOW_PHASE: &str = "lume-window-phase";
const WINDOW_BACKGROUND: Color = Color::hex(0x100d18);
const LOGO_OPEN: f64 = 1.20;
const LOGO_CLOSE: f64 = 0.85;

struct Rustify {
    #[cfg(windows)]
    start_minimized: bool,
    window: Option<Arc<Window>>,
    #[cfg(windows)]
    youtube_login: youtube_login::native::Login,
    #[cfg(windows)]
    clip_sync: clip_sync::native::Clip,
    auth: Auth,
    /// Whether the last connect attempt started the browser device flow.
    auth_device: bool,
    rx: mpsc::Receiver<Auth>,
    task: Option<tokio::task::JoinHandle<()>>,
    desk: Option<Desk>,
    glow: Option<ImageId>,
    login_since: Option<f64>,
    /// The proxy form of the sign-in screen, while it is open.
    proxy: Option<proxy::Form>,
    css: css::CssWatcher,
    /// See [`display_scale`]. `None` until there was a monitor to measure.
    display: Option<f32>,
    /// Saved interface settings used before the account session is ready.
    stored_zoom: i8,
    stored_reduce: bool,
    stored_skin: Option<Skin>,
    mini: mini::MiniWindow,
}
/// The smallest window the layout is made for, in points.
const MIN_SIZE: (f32, f32) = (760., 540.);
/// The interface at 100 %, compared to the points its layout is counted in.
const USUAL: f32 = 1.07;
/// How much larger that is on a monitor with `points` along its short side. Monitors grow with
/// their resolution, but only about half as fast: 1.15 for QHD and 1.41 for 4K without scaling.
fn display_scale(points: f32) -> f32 {
    (points / 1080.).sqrt().clamp(1., 1.5)
}
fn signed_out() -> PathBuf {
    user_data::data_dir().join("signed-out")
}
impl Rustify {
    /// Measures the monitor of the window. Returns whether that changes how large things are.
    fn measure_display(&mut self) -> bool {
        let Some(w) = &self.window else { return false };
        // Wayland tells which monitor a window is on once it is there, so the first look guesses.
        let guess = cfg!(target_os = "linux") && self.display.is_none();
        let monitor = w.current_monitor().or_else(|| guess.then(|| w.available_monitors().next())?);
        // On Windows winit panics when asked for the size of a monitor that was just unplugged.
        let Some(m) = monitor.filter(|m| !cfg!(windows) || m.refresh_rate_millihertz().is_some()) else { return false };
        let size = m.size();
        let display = display_scale(size.width.min(size.height) as f32 / w.scale_factor() as f32);
        self.display.replace(display) != Some(display)
    }
    fn sync_tray_visibility(&self) {
        tray::set_visible(self.window.as_ref().is_some_and(|w| {
            w.is_visible() != Some(false) && w.is_minimized() != Some(true)
        }));
    }
    fn pump_tray(&mut self, ctx: &mut Context) {
        let mut show = false;
        let mut hide = false;
        let mut quit = false;
        while let Some(command) = tray::next() {
            match command {
                tray::Command::Show => show = true,
                tray::Command::Hide => hide = true,
                tray::Command::Quit => quit = true,
                tray::Command::Toggle => {
                    if let Some(d) = self.desk.as_mut() {
                        d.toggle()
                    }
                }
                tray::Command::Next => {
                    if let Some(d) = self.desk.as_mut() {
                        d.skip(1)
                    }
                }
                tray::Command::Previous => {
                    if let Some(d) = self.desk.as_mut() {
                        d.skip(-1)
                    }
                }
            }
        }
        if let Some(d) = self.desk.as_mut() {
            d.pump_hotkeys(ctx)
        }
        if quit {
            ctx.host_commands.push(HostCommand::Close);
        } else if show {
            ctx.show_window();
            tray::set_visible(true);
            if let Some(d) = self.desk.as_mut() {
                d.v.transition = Transition::Reveal;
                d.v.transition_at = -1.;
                d.v.entered = -1.;
                d.v.prev_route = None;
                d.v.prev_page = None;
                d.v.loading_done = None;
                d.v.loading_since = None;
            } else {
                self.login_since = None;
            }
        } else if hide {
            ctx.hide_window();
            tray::set_visible(false);
        }
    }
    fn window_transition(&mut self, ctx: &mut Context) -> bool {
        let key = Id::new(WINDOW_PHASE);
        let reduced = self.desk.as_ref().map_or(self.stored_reduce, |d| d.extra.reduce);
        let mut phase = ctx.get::<WindowPhase>(key);
        if matches!(phase, WindowPhase::Start) {
            phase = if reduced || cfg!(test) { WindowPhase::Ready } else { WindowPhase::Opening(ctx.time) };
            ctx.set(key, phase);
        }
        match phase {
            WindowPhase::Opening(start) | WindowPhase::Closing(start) => {
                let opening = matches!(phase, WindowPhase::Opening(_));
                let duration = if opening { LOGO_OPEN } else { LOGO_CLOSE };
                let progress = ((ctx.time - start) / duration).clamp(0., 1.) as f32;
                if progress >= 1. || reduced {
                    ctx.set(key, if opening { WindowPhase::Ready } else { WindowPhase::Quit });
                    if !opening {
                        ctx.host_commands.push(HostCommand::Close);
                    }
                    return !opening;
                }
                // Hold the assembled logo briefly on both transitions.
                let motion = if opening {
                    (progress / 0.36).min(1.)
                } else {
                    ((progress - 0.35) / 0.65).max(0.)
                };
                let settling = motion * motion * (3. - 2. * motion);
                let scale = if opening { 0.9 + 0.1 * settling } else { 1. - 0.1 * settling };
                let dissolve = ((progress - 0.66) / 0.34).clamp(0., 1.);
                let veil = if opening { 1. - dissolve * dissolve * (3. - 2. * dissolve) } else { 1. };
                let opacity = if opening { settling * veil } else { 1. - settling };
                let area = ctx.screen;
                let layer = ctx.layer(Id::new("lume-logo-transition"), Order::Tooltip);
                let mut painter = ctx.painter(layer, area);
                painter.fill(area, 0., WINDOW_BACKGROUND.fade(veil));
                if let Some(glow) = self.glow {
                    let light = Rect::from_center_size(area.center(), Vec2::splat(280. * scale));
                    painter.image(light, 0., glow, UV, Color::hex(0xdaab65).fade(0.28 * opacity));
                }
                let mut ui = Ui::new(ctx, layer, Id::new("lume-logo"), area);
                ui.opacity = opacity;
                lume_logo(&mut ui, Rect::from_center_size(area.center(), Vec2::splat(104. * scale)));
                ctx.request_repaint_after(Duration::from_millis(16));
                true
            }
            WindowPhase::Confirm => {
                let screen = ctx.screen;
                ctx.background().fill(screen, 0., Color::hex(0x15111e));
                let size = vec2(screen.width().min(388.) - 16., screen.height().min(242.) - 12.);
                let area = Rect::from_center_size(screen.center(), size);
                let mut choice = 0;
                Panel::new("lume-close-dialog", area).padding(12.).corner(24.).order(Order::Modal).show(ctx, |ui| {
                    let content = ui.available();
                    let width = content.width();
                    let h = (content.height() - 50.).max(0.) / 3.;
                    center(ui, sub(content, 0., 0., width, 40.), tr("Close Lume?"), 19., Weight::Bold, WHITE);
                    for (index, label) in ["Minimize Lume", "Quit Lume", "Cancel"].into_iter().enumerate() {
                        let r = sub(content, 0., 42. + index as f32 * h, width, (h - 4.).max(0.));
                        if pill(ui, ("close-action", index), r, tr(label), None, index == 0) {
                            choice = index + 1;
                        }
                    }
                });
                if choice == 1 {
                    ctx.set(key, WindowPhase::Ready);
                    if tray::enabled() && self.desk.as_ref().is_none_or(|d| d.extra.close_behavior == CloseBehavior::MinimizeToTray) {
                        ctx.hide_window();
                        tray::set_visible(false);
                    } else if let Some(window) = &self.window {
                        window.set_minimized(true);
                    }
                } else if choice == 2 {
                    ctx.set(key, WindowPhase::Closing(ctx.time));
                } else if choice == 3 || ctx.input.take_key(Key::Escape) {
                    ctx.set(key, WindowPhase::Ready);
                }
                if choice != 0 || matches!(ctx.get::<WindowPhase>(key), WindowPhase::Ready) {
                    ctx.set_focus(None);
                    ctx.request_repaint();
                }
                true
            }
            _ => false,
        }
    }
    fn shutdown(&mut self) {
        if let Some(d) = self.desk.as_mut() {
            d.save();
            d.player.stop();
            if let Some(r) = &d.presence {
                r.clear()
            }
            d.media = None;
            d.hotkeys = None;
        }
        tray::shutdown();
    }
    fn poll_auth(&mut self) {
        while let Ok(event) = self.rx.try_recv() {
            match event {
                Auth::Ready(s) => {
                    self.desk = Some(Desk::new(s));
                    self.login_since = None;
                    self.proxy = None;
                    self.auth = Auth::Checking;
                }
                Auth::Approved(s) => {
                    if login::save_stored_session(&s).is_ok() {
                        let _ = std::fs::remove_file(signed_out());
                        self.connect(false);
                    } else {
                        self.auth =
                            Auth::Start(tr("Can’t save the session. Check disk permissions."))
                    }
                }
                e => self.auth = e,
            }
        }
    }
    fn connect(&mut self, device: bool) {
        // Only pairing is cut off. A check of the saved login may be about to store a new token,
        // and the old one is worth nothing then.
        if let Some(t) = self.task.take().filter(|_| self.auth_device) {
            t.abort()
        }
        self.auth_device = device;
        let (tx, rx) = mpsc::channel();
        self.rx = rx;
        self.auth = Auth::Checking;
        self.task = Some(tokio::spawn(async move {
            let event = if !device {
                match AuthSession::from_default().await {
                    Ok(s) => Auth::Ready(s),
                    // A saved login that merely couldn't be checked is still good.
                    Err(e)
                        if login::poll_retryable(&e)
                            && login::load_stored_session().is_some() =>
                    {
                        Auth::Start(tr("Couldn't reach Spotify. Check your connection."))
                    }
                    Err(_) => Auth::Start(tr("Connect your Spotify account to get started.")),
                }
            } else {
                Self::pair(&tx).await
            };
            let _ = tx.send(event);
        }));
    }
    async fn pair(tx: &mpsc::Sender<Auth>) -> Auth {
        let Ok(d) = login::start_device_login(login::DEFAULT_SCOPES).await else {
            return Auth::Start(tr("Couldn’t request a code. Try again."));
        };
        let end = Instant::now() + Duration::from_secs(d.expires_in.min(3600));
        let _ = tx.send(Auth::Waiting {
            code: d.user_code,
            url: if d.verification_uri_complete.is_empty() {
                d.verification_uri.clone()
            } else {
                d.verification_uri_complete
            },
            base: d.verification_uri,
            end,
        });
        let mut wait = Duration::from_secs(d.interval.clamp(1, 60));
        loop {
            tokio::time::sleep(wait).await;
            if Instant::now() >= end {
                break;
            }
            match login::poll_device_token(&d.device_code).await {
                Ok(login::DevicePoll::Pending) => (),
                Ok(login::DevicePoll::SlowDown) => wait += login::SLOW_DOWN,
                Ok(login::DevicePoll::Denied) => {
                    return Auth::Start(tr("Request declined. You can try again."))
                }
                Ok(login::DevicePoll::Expired) => break,
                Ok(login::DevicePoll::Approved(mut session)) => {
                    session.username = login::fetch_current_username(&session.access_token).await;
                    return Auth::Approved(session);
                }
                // One lost request must not throw away a code that is still valid.
                Err(e) if login::poll_retryable(&e) => (),
                Err(_) => {
                    return Auth::Start(tr("Couldn't verify this code. Check your connection."))
                }
            }
        }
        Auth::Start(tr("Your code expired. Request a new one."))
    }
    fn login_screen(&mut self, ctx: &mut Context) {
        use updater::{update_primary, update_secondary};
        let t = if ctx.theme.reduce_motion {
            1.
        } else {
            stage::phase(ctx.time, *self.login_since.get_or_insert(ctx.time), 0.36)
        };
        if t < 1. {
            ctx.request_repaint();
        }
        welcome_panel("sign", ctx.screen, t, 0.).show(ctx, |ui| {
            let a = ui.available();
            let w = a.width();
            let primary = sub(a, 142., 306., w - 142., 58.);
            let secondary = sub(a, 0., 306., 130., 58.);
            if let Some(form) = &mut self.proxy {
                welcome_header(ui, tr("Proxy settings"), "");
                text(ui, sub(a, 0., 124., w - 276., 36.), tr("Proxy type"), 15., Weight::Medium, WHITE);
                form.mode(ui, sub(a, w - 266., 124., 266., 36.));
                // Escape first leaves the field. That happens while it is drawn, so ask before.
                let typing = form.typing;
                ui.in_rect("proxy", sub(a, 0., 172., w, 122.), |ui| form.fields(ui));
                let applied = ui.add_enabled(form.ready(), |ui| update_primary(ui, primary, tr("Apply and reconnect"), false, 0., false)) && form.apply(ui.ctx);
                if applied || update_secondary(ui, secondary, tr("Cancel")) || !typing && ui.ctx.input.take_key(Key::Escape) {
                    self.proxy = None
                }
                if applied && !(signed_out().exists() && matches!(self.auth, Auth::Start(_))) {
                    // A saved login may only have needed a way to Spotify.
                    self.connect(self.auth_device && login::load_stored_session().is_none())
                }
                return;
            }
            match &self.auth {
                Auth::Waiting {
                    code,
                    url,
                    base,
                    end,
                } => {
                    welcome_header(
                        ui,
                        tr("Connect Spotify"),
                        tr("Enter this code on the Spotify pairing page.")
                    );
                    let code_box = sub(a, 80., 147., w - 160., 68.);
                    surface(ui, code_box, 21., 0.25);
                    center(ui, code_box.shrink(8.), code, 36., Weight::Bold, ACCENT);
                    center(
                        ui,
                        sub(a, 0., 222., w, 26.),
                        base,
                        14.,
                        Weight::Medium,
                        WHITE,
                    );
                    if update_primary(ui, primary, tr("Open in browser"), false, 0., false)
                        && url.starts_with("https://")
                    {
                        ui.ctx
                            .host_commands
                            .push(rust_glass::context::HostCommand::OpenUrl(url.clone()))
                    }
                    let secs = end.saturating_duration_since(Instant::now()).as_secs();
                    center(
                        ui,
                        sub(a, 0., 249., w, 28.),
                        &tf(
                            "Waiting for approval  ·  {time}",
                            &[("time", &format!("{}:{:02}", secs / 60, secs % 60))],
                        ),
                        14.,
                        Weight::Medium,
                        MUTED,
                    );
                    ui.ctx.request_repaint_after(Duration::from_millis(250));
                    if update_secondary(ui, secondary, tr("Cancel"))
                        || ui.ctx.input.take_key(Key::Escape)
                    {
                        if let Some(task) = self.task.take() {
                            task.abort()
                        }
                        self.rx = mpsc::channel().1;
                        self.auth = Auth::Start(tr("Sign in when you’re ready."));
                    }
                }
                Auth::Start(msg) => {
                    welcome_header(ui, tr("Welcome to Lume"), msg);
                    let retry = !signed_out().exists();
                    center(
                        ui,
                        sub(a, 0., 178., w, 32.),
                        tr("Sign in through your browser"),
                        18.,
                        Weight::Semibold,
                        WHITE,
                    );
                    center(
                        ui,
                        sub(a, 0., 213., w, 28.),
                        tr("Use a one-time code to link this device to Spotify."),
                        14.,
                        Weight::Regular,
                        MUTED,
                    );
                    let slot = if retry {
                        primary
                    } else {
                        sub(a, 0., 306., w, 58.)
                    };
                    if update_primary(ui, slot, tr("Sign in with Spotify"), false, 0., false) {
                        self.connect(true)
                    } else if retry && update_secondary(ui, secondary, tr("Retry")) {
                        if self.auth_device || login::load_stored_session().is_none() {
                            self.connect(true)
                        } else {
                            self.connect(false)
                        }
                    }
                }
                _ => {
                    welcome_header(ui, tr("Lume"), tr("Connecting to Spotify…"));
                    ui.in_rect("busy", sub(a, w * 0.5 - 14., 210., 28., 28.), |ui| {
                        ui.spinner();
                    });
                    ui.ctx.request_repaint_after(Duration::from_millis(100));
                }
            }
            if !matches!(self.auth, Auth::Waiting { .. }) {
                let ytm_label = "YouTube Music";
                let ytm_w = ui.ctx.measure(ytm_label, 14., Weight::Semibold).x + 42.;
                let proxy_label = tr("Proxy settings");
                let proxy_w = ui.ctx.measure(proxy_label, 14., Weight::Semibold).x + 36.;
                let total_w = ytm_w + 10. + proxy_w;
                let left = (w - total_w) * 0.5;
                if pill(ui, "continue-ytm", sub(a, left, 255., ytm_w, 34.), ytm_label, Some(Icon::Play), false) {
                    if let Some(task) = self.task.take() {
                        task.abort();
                    }
                    self.desk = Some(Desk::new_ytm());
                    self.login_since = None;
                    self.proxy = None;
                }
                if pill(ui, "proxy-settings", sub(a, left + ytm_w + 10., 255., proxy_w, 34.), proxy_label, None, false) {
                    self.proxy = Some(proxy::Form::default())
                }
            }
        });
    }
}
impl Rustify {
    /// The chosen version of the interface. `None` before the first choice.
    fn skin(&self) -> Option<Skin> {
        self.desk.as_ref().map_or(self.stored_skin, |d| d.extra.skin)
    }
    fn apply_skin(&self, ctx: &mut Context) {
        let skin = self.skin().unwrap_or_default();
        css::set_skin(skin);
        Look::of(skin).apply(ctx)
    }
}
impl App for Rustify {
    #[cfg(windows)]
    fn auxiliary_windows(&mut self, event_loop: &rust_glass::winit::event_loop::ActiveEventLoop) {
        if let Some(desk) = &self.desk {
            let audio = desk.player.snapshot();
            if self.clip_sync.service(event_loop, &audio, desk.extra.playback_effects.speed, &mut self.youtube_login) && audio.is_playing() {
                desk.player.send(PlayerCommand::SetPaused(true));
            }
        }
        if self.youtube_login.service(event_loop) {
            if let Some(window) = &self.window { window.request_redraw(); }
        }
    }

    #[cfg(windows)]
    fn auxiliary_interval(&self) -> Option<Duration> {
        self.youtube_login.is_open().then_some(Duration::from_millis(250))
    }

    #[cfg(windows)]
    fn auxiliary_window_event(&mut self, id: rust_glass::winit::window::WindowId, event: &rust_glass::winit::event::WindowEvent) {
        self.youtube_login.event(id, event);
        self.clip_sync.event(id, event);
    }

    fn zoom(&self) -> f32 {
        // Spotify's 100 % is about a step smaller than the glass layout's usual size.
        let usual = if self.skin() == Some(Skin::Spotify) { USUAL * 0.9 } else { USUAL };
        usual
            * self.display.unwrap_or(1.)
            * self
                .desk
                .as_ref()
                .map_or_else(|| zoom(self.stored_zoom), |d| zoom(d.extra.zoom))
    }
    fn decorations(&self) -> bool {
        !chrome::OWN_FRAME
    }
    fn corner_radius(&self) -> f32 {
        // DWM rounds the window on Windows.
        if cfg!(any(windows, target_os = "macos")) {
            0.
        } else {
            14.
        }
    }
    fn minimized_interval(&self) -> Option<Duration> {
        Some(Duration::from_millis(if self.desk.as_ref().is_some_and(Desk::remote_ab_active) { 125 } else { 400 }))
    }
    fn minimized_update(&mut self) {
        if let Some(d)=&mut self.desk {d.updater.automatic();}
        self.poll_auth();
        self.sync_tray_visibility();
        if let Some(d) = &mut self.desk {
            let a = d.player.snapshot();
            d.poll_remote_ab_minimized(&a);
            d.local = a.clone();
            d.mix_tick();
            if let Some(media) = &mut d.media {
                d.v.media_error = media.sync(&a).is_err();
            }
            if d.v.connect_remote.is_empty() {
                d.audio = a;
            }
            d.sleep_poll(None);
            d.sync_discord();
            d.sync_tray();
        }
    }
    fn frame_limit(&self) -> Option<Duration> {
        self.desk.as_ref().and_then(|d| {
            if d.extra.eco {
                Some(Duration::from_micros(33333))
            } else {
                d.extra.fps_limit.interval()
            }
        })
    }
    fn host_window(&mut self, w: Arc<Window>) {
        chrome::native_frame(&w, true);
        tray::init(w.clone());
        tray::set_visible(true);
        #[cfg(windows)]
        if self.start_minimized {
            chrome::show_minimized(&w);
        }
        self.css.set_window(w.clone());
        self.window = Some(w);
        self.measure_display();
    }
    fn window_dropped(&mut self) {
        #[cfg(windows)]
        {
            self.youtube_login = Default::default();
            self.clip_sync = Default::default();
        }
        self.window = None;
        self.css.clear_window();
        self.mini = mini::MiniWindow::default();
        tray::set_visible(false);
    }
    fn woken(&mut self, ctx: &mut Context) {
        self.pump_tray(ctx);
        // A covered window gets no frames, and the next song still needs its transition.
        if let Some(d) = self.desk.as_mut() {
            d.local = d.player.snapshot();
            d.mix_tick()
        }
    }
    fn closed(&mut self) {
        if let Some(d) = &mut self.desk {
            if let Some(p) = d.presence.take() {
                p.clear()
            }
            d.connect.close()
        }
    }

    fn setup(&mut self, ctx: &mut Context) {
        tray::set_waker(ctx.waker());
        ctx.theme.dark = true;
        ctx.theme.accent = ACCENT;
        ctx.theme.body_size = 15.;
        ctx.theme.scroll_bars = true;
        for font in [
            include_bytes!("../../../assets/fonts/SpotifyMixUI-Regular.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUI-Bold.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUI-Cyrl-Regular.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUI-Cyrl-Bold.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUITitle-Bold.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUITitle-Extrabold.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUITitle-Cyrl-Bold.ttf").as_slice(),
            include_bytes!("../../../assets/fonts/SpotifyMixUITitle-Cyrl-Extrabold.ttf").as_slice(),
        ] {
            ctx.text.add_font(font.to_vec());
        }
        ctx.text.sans = "Spotify Mix UI".into();
        ctx.text.title = "Spotify Mix UI Title".into();
        ctx.text.sans_cyrillic = "Spotify Mix UI Cyrillic".into();
        ctx.text.title_cyrillic = "Spotify Mix UI Title Cyrillic".into();
        self.apply_skin(ctx);
        ctx.theme.reduce_motion = self.stored_reduce || native::system_reduce_motion();
        ctx.quality = Quality::Reduced;
        self.css.poll();
        css::apply_to_context(ctx, ACCENT);
        self.glow = Some(glow(ctx));
        let stored_ytm = std::fs::read(user_data::data_dir().join("interface.json"))
            .ok()
            .and_then(|b| serde_json::from_slice::<model::Extras>(&b).ok())
            .is_some_and(|e| e.service == MusicService::YouTubeMusic);
        let has_spotify_session = login::load_stored_session().is_some();
        if (stored_ytm && signed_out().exists()) || (!signed_out().exists() && !has_spotify_session) {
            self.desk = Some(Desk::new_ytm());
        } else if !signed_out().exists() {
            self.connect(false)
        }
    }
    fn update(&mut self, ctx: &mut Context, info: &FrameInfo) {
        let screen = ctx.screen;
        ctx.background().fill(screen, 0., WINDOW_BACKGROUND);
        ctx.request_repaint_after(Duration::from_millis(400));
        if self.measure_display() {
            ctx.request_repaint()
        }
        self.sync_tray_visibility();
        self.poll_auth();
        if let Some(d) = self.desk.as_mut() {
            d.pump_hotkeys(ctx);
        }
        self.css
            .set_enabled(self.desk.as_ref().is_some_and(|d| d.extra.custom_css));
        self.css.poll();
        css::apply_to_context(ctx, ACCENT);
        if let Some(w) = self.window.as_deref() {
            self.mini.observe(w);
        }
        let phase = ctx.get::<WindowPhase>(Id::new(WINDOW_PHASE));
        if matches!(phase, WindowPhase::Confirm | WindowPhase::Closing(_)) && self.window_transition(ctx) {
            #[cfg(windows)]
            {
                self.youtube_login = Default::default();
            self.clip_sync = Default::default();
            }
            if let Some(desk) = &mut self.desk {
                desk.tick(ctx);
            }
            return;
        }
        let mut drew_mini = false;
        if self.skin().is_none() {
            if let Some(d) = self.desk.as_mut() {
                d.tick(ctx)
            }
            background(ctx, self.glow.unwrap(), 0x8056fa);
            if let Some(skin) = skin::choose(ctx) {
                self.stored_skin = Some(skin);
                match self.desk.as_mut() {
                    Some(d) => d.set_skin(ctx, skin),
                    None => skin::store(skin),
                }
            }
        } else if let Some(d) = self.desk.as_mut() {
            d.tick(ctx);
            if self.mini.active() && !d.can_mini_player() {
                if let Some(w) = self.window.as_deref() { self.mini.exit(w); }
                d.v.mini_artwork.clear(ctx);
                d.v.mini_lyrics.clear();
            }
            if self.mini.active() {
                drew_mini = true;
                if let Some(action) = d.mini_ui(ctx, self.glow.unwrap(), self.mini.lyrics_open()) {
                    if action == mini::MiniAction::Restore {
                        if let Some(w) = self.window.as_deref() { self.mini.exit(w); }
                        d.v.mini_artwork.clear(ctx);
                        d.v.mini_lyrics.clear();
                        ctx.set_focus(None);
                        ctx.request_repaint();
                    } else if action == mini::MiniAction::Lyrics {
                        if let Some(w) = self.window.as_deref() { self.mini.toggle_lyrics(w); }
                        ctx.request_repaint();
                    } else {
                        d.mini_action(action, ctx.time);
                    }
                }
            } else {
                d.shell(ctx, self.glow.unwrap());
                if std::mem::take(&mut d.v.mini_requested) && d.can_mini_player() {
                    if let Some(w) = self.window.as_deref() {
                        if self.mini.enter(w) {
                            d.v.search_history_open = false;
                            d.v.editing = false;
                            ctx.set_focus(None);
                            ctx.request_repaint();
                        }
                    }
                }
            }
            #[cfg(windows)]
            if let Some(window) = self.window.as_deref() {
                let videos = Id::new("lume-videos");
                if ctx.get::<bool>(videos) {
                    self.clip_sync.browse = true;
                    ctx.set(videos, false);
                }
                let clip_key = Id::new("sync-youtube-clip");
                self.clip_sync.request(ctx.get::<Option<String>>(clip_key));
                ctx.set(clip_key, None::<String>);
                if self.clip_sync.take_error() {
                    ctx.toast(Some(Icon::Warning), tr("Couldn’t open the video player."));
                }
                use youtube_login::{native::Outcome, LoginCommand};
                let key = Id::new("youtube-login-command");
                let command = ctx.get::<LoginCommand>(key);
                if command == LoginCommand::ResetSession {
                    self.clip_sync = Default::default();
                }
                self.youtube_login.request(command);
                ctx.set(key, LoginCommand::None);
                if let Some(outcome) = self.youtube_login.take_outcome() {
                    match outcome {
                        Outcome::Account(account) => {
                            d.v.youtube_login_started = Some(ctx.time);
                            d.sync_youtube_web_session(Some(account), ctx);
                        }
                        other => {
                            d.v.youtube_login_pending = false;
                            d.v.youtube_login_started = None;
                            let message = match other {
                                Outcome::Cancelled => "YouTube sign-in was canceled.",
                                Outcome::Timeout => "YouTube sign-in timed out. Try again.",
                                Outcome::PageUnavailable => "Google’s sign-in page didn’t load. Try again.",
                                _ => "Couldn’t update the YouTube account. Try again.",
                            };
                            ctx.toast(Some(Icon::Info), tr(message));
                        }
                    }
                }
                let _ = window;
            }
            d.windows(self.window.as_deref());
            d.copy_debug_info(ctx, self.window.as_deref(), info);
            if d.v.logout {
                if std::fs::write(signed_out(), b"").is_ok() && login::logout().is_ok() {
                    if let Some(w) = self.window.as_deref() { self.mini.exit(w); }
                    d.v.mini_artwork.clear(ctx);
                    d.v.mini_lyrics.clear();
                    self.stored_zoom = d.extra.zoom;
                    self.stored_reduce = d.extra.reduce;
                    self.stored_skin = d.extra.skin;
                    d.extra.local_recent.clear();
                    d.extra.hidden_recent.clear();
                    d.shutdown(ctx);
                    self.desk = None;
                    #[cfg(windows)]
                    tray::thumbnail::status(None);
                    self.auth = Auth::Start(tr("Sign in to listen on this device."));
                } else {
                    d.v.logout = false;
                    let _ = std::fs::remove_file(signed_out());
                    ctx.toast(Some(Icon::Warning), tr("Couldn’t sign out. Try again."))
                }
            }
            if let Some(d) = self.desk.as_mut().filter(|d| d.v.login_spotify) {
                self.stored_zoom = d.extra.zoom;
                self.stored_reduce = d.extra.reduce;
                self.stored_skin = d.extra.skin;
                d.extra.service = MusicService::Spotify;
                d.shutdown(ctx);
                self.desk = None;
                self.auth = Auth::Start(tr("Connect your Spotify account to get started."));
                self.connect(true);
            }
            if let Some(d) = self.desk.as_mut().filter(|d| d.v.reconnect) {
                self.stored_zoom = d.extra.zoom;
                self.stored_reduce = d.extra.reduce;
                self.stored_skin = d.extra.skin;
                d.shutdown(ctx);
                self.desk = None;
                self.connect(false);
            }
        } else {
            if let Some(w) = self.window.as_deref() { self.mini.exit(w); }
            self.apply_skin(ctx);
            background(ctx, self.glow.unwrap(), 0x8056fa);
            self.login_screen(ctx)
        }
        if !drew_mini {
            if let Some(w) = &self.window {
                chrome::controls(ctx, w)
            }
        }
        self.mini.finish_frame(ctx, drew_mini);
        if matches!(phase, WindowPhase::Start | WindowPhase::Opening(_)) {
            self.window_transition(ctx);
        }
    }
    fn file_dropped(&mut self, ctx: &mut Context, p: &std::path::Path) {
        if let Some(d) = self.desk.as_mut() {
            if p.is_dir() {
                d.add_folder(p.to_string_lossy().into_owned());
                d.go(Route::Files)
            } else if local_files::is_audio_file(p) {
                d.add_file(p);
                d.go(Route::Files)
            } else {
                ctx.toast(Some(Icon::Warning), tr("This file type can’t be played"))
            }
        }
    }
    fn close_requested(&mut self, ctx: &mut Context) -> bool {
        let key = Id::new(WINDOW_PHASE);
        let phase = ctx.get::<WindowPhase>(key);
        let replacing = self.desk.as_ref().is_some_and(|d| d.updater.installed || d.updater.restarting());
        if matches!(phase, WindowPhase::Quit) || replacing || tray::exiting() {
            self.shutdown();
            return true;
        }
        if !matches!(phase, WindowPhase::Closing(_) | WindowPhase::Confirm) {
            ctx.close_popups();
            ctx.set_focus(None);
            ctx.set(key, WindowPhase::Confirm);
        }
        ctx.request_repaint();
        false
    }
}
fn run_app() -> Result<(), String> {
    #[cfg(windows)]
    if let Some(result) = setup::startup() {
        return result;
    }
    let handoff = std::env::args_os()
        .skip(1)
        .any(|arg| arg.to_str() == Some("--replace-instance"));
    #[cfg(windows)]
    rustify_core::time_zone::set_platform_lookup(native::time_zone);
    #[cfg(windows)]
    let startup = autostart::Mode::from_arg(
        std::env::args_os()
            .nth(1)
            .as_deref()
            .and_then(std::ffi::OsStr::to_str),
    );
    #[cfg(windows)]
    let background = startup != autostart::Mode::Off;
    #[cfg(not(windows))]
    let background = false;
    let instance = match instance::acquire(handoff, background) {
        instance::Start::First(guard) => guard,
        instance::Start::Existing => return Ok(()),
    };
    let rt = tokio::runtime::Builder::new_multi_thread()
        .worker_threads(4)
        .enable_all()
        .build()
        .map_err(|e| e.to_string())?;
    let entered = rt.enter();
    let stored = std::fs::read(user_data::data_dir().join("interface.json"))
        .ok()
        .and_then(|b| serde_json::from_slice::<model::Extras>(&b).ok());
    css::set_colors(stored.as_ref().map_or_else(Default::default, |e| e.colors));
    let app = Rustify {
        #[cfg(windows)]
        start_minimized: startup == autostart::Mode::Minimized,
        window: None,
        #[cfg(windows)]
        youtube_login: Default::default(),
        #[cfg(windows)]
        clip_sync: Default::default(),
        auth: Auth::Start(tr("Sign in to listen on this device.")),
        auth_device: false,
        rx: mpsc::channel().1,
        task: None,
        desk: None,
        glow: None,
        login_since: None,
        proxy: None,
        css: css::CssWatcher::new(css::default_css_path()),
        display: None,
        stored_zoom: stored.as_ref().map_or(0, |e| e.zoom),
        stored_reduce: stored.as_ref().is_some_and(|e| e.reduce),
        stored_skin: stored.as_ref().and_then(|e| e.skin),
        mini: mini::MiniWindow::default(),
    };
    let result = run(
        Options {
            #[cfg(windows)]
            visible: !app.start_minimized,
            title: "Lume".into(),
            app_id: "lume".into(),
            icon: Some(chrome::app_icon()),
            size: (1340. * USUAL, 844. * USUAL),
            min_size: MIN_SIZE,
            ..Default::default()
        },
        app,
    );
    drop(entered);
    // Dropping the runtime would wait for a running file scan or an open folder dialog.
    rt.shutdown_timeout(Duration::from_millis(250));
    drop(instance);
    result
}

fn report_startup_error(error: &str) {
    let dir = user_data::data_dir();
    let _ = std::fs::create_dir_all(&dir);
    let _ = std::fs::write(dir.join("startup-error.log"), format!("{error}\n"));
    #[cfg(windows)]
    {
        use windows::core::PCWSTR;
        use windows::Win32::UI::WindowsAndMessaging::{MessageBoxW, MB_ICONERROR, MB_OK};
        let body: Vec<u16> = format!("Lume couldn’t start:\n\n{error}")
            .encode_utf16()
            .chain(Some(0))
            .collect();
        let title: Vec<u16> = "Lume".encode_utf16().chain(Some(0)).collect();
        unsafe {
            MessageBoxW(
                None,
                PCWSTR(body.as_ptr()),
                PCWSTR(title.as_ptr()),
                MB_OK | MB_ICONERROR,
            );
        }
    }
    #[cfg(not(windows))]
    eprintln!("Lume couldn’t start: {error}");
}

#[test]
fn larger_monitors_get_a_larger_interface() {
    let at = |points: f32| (display_scale(points) * 100.).round() / 100.;
    assert_eq!([1080., 1440., 2160.].map(at), [1., 1.15, 1.41]);
    assert_eq!(at(768.), 1., "a small one keeps its points");
    assert_eq!(at(0.), 1., "and so does one of unknown size");
    assert_eq!(at(8640.), 1.5);
}

fn main() {
    native::tune_allocator();
    let _ = i18n::init_for_launch();
    if let Err(error) = run_app() {
        report_startup_error(&error);
    }
}

struct Desk {
    #[cfg(windows)]
    startup: Option<(Instant, autostart::Mode)>,
    #[cfg(windows)]
    setup_child: Option<std::process::Child>,
    dj: dj::PanelState,
    dj_access: Option<bool>,
    connect: connect::Receiver,
    media: Option<media::Media>,
    hotkeys: Option<hotkeys::Hotkeys>,
    jobs: Jobs,
    rx: mpsc::Receiver<Event>,
    player: Player,
    audio: Arc<PlayerState>,
    local: Arc<PlayerState>,
    prefs: Preferences,
    extra: Extras,
    downloads: OfflineManifest,
    download: Option<offline::ActiveDownload>,
    presence: Option<discord::DiscordPresence>,
    route: Route,
    pages: Pages,
    loading: HashMap<Route, u64>,
    errors: HashMap<Route, &'static str>,
    serial: u64,
    likes: HashSet<String>,
    pending: Option<changes::Undo>,
    art: Art,
    movie: playback::Movie,
    mixer: mixer::Mixer,
    updater: updater::Updater,
    news: Option<updater::News>,
    v: View,
    look: Look,
    spotify_authed: bool,
    service_pages: HashMap<MusicService, Pages>,
    service_route: HashMap<MusicService, Route>,
    #[cfg(feature = "lab")]
    lab: lab::Lab,
}
