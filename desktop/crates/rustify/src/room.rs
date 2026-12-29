//! Opt-in listening rooms on a trusted IPv4 LAN or private VPN.
use super::*;
use std::io;
use std::net::{Ipv4Addr, SocketAddrV4, UdpSocket};
use uuid::Uuid;

#[derive(Default)]
pub struct Room {
    connection: Option<Connection>,
    invite: String,
    message: String,
    expanded: bool,
    host_idle: bool,
    pending: Option<(String, Instant)>,
}

enum Connection {
    Host(UdpSocket, Uuid),
    Guest {
        socket: UdpSocket,
        key: Uuid,
        nonce: Uuid,
        poll: Instant,
        seen: Instant,
    },
}

#[derive(serde::Serialize, serde::Deserialize)]
struct Playback {
    id: String,
    title: String,
    artist: String,
    duration: u64,
    position: u64,
    playing: bool,
}

fn valid_id(id: &str) -> bool {
    id.len() == 11
        && id
            .bytes()
            .all(|c| c.is_ascii_alphanumeric() || c == b'-' || c == b'_')
}

fn private(ip: Ipv4Addr) -> bool {
    ip.is_private()
        || ip.is_loopback()
        || ip.is_link_local()
        || (ip.octets()[0] == 100 && (64..128).contains(&ip.octets()[1]))
}

impl Room {
    pub fn active(&self) -> bool {
        self.connection.is_some()
    }

    fn host(&mut self) -> io::Result<()> {
        let route = UdpSocket::bind("0.0.0.0:0")?;
        // UDP connect selects the local interface without sending a datagram.
        route.connect("192.0.2.1:9")?;
        let ip = route.local_addr()?.ip();
        let std::net::IpAddr::V4(ip) = ip else {
            return Err(io::ErrorKind::AddrNotAvailable.into());
        };
        if !private(ip) {
            return Err(io::ErrorKind::AddrNotAvailable.into());
        }
        self.host_at(ip)
    }

    fn host_at(&mut self, ip: Ipv4Addr) -> io::Result<()> {
        let socket = UdpSocket::bind((ip, 0))?;
        socket.set_nonblocking(true)?;
        let key = Uuid::new_v4();
        self.invite = format!("lume-room://{}/{key}", socket.local_addr()?);
        self.connection = Some(Connection::Host(socket, key));
        self.message = "Sala aberta. Compartilhe o convite na sua rede privada.".into();
        Ok(())
    }

    fn join(&mut self) -> Result<(), ()> {
        let (addr, key) = self
            .invite
            .trim()
            .strip_prefix("lume-room://")
            .and_then(|s| s.split_once('/'))
            .ok_or(())?;
        let addr = addr.parse::<SocketAddrV4>().map_err(|_| ())?;
        if !private(*addr.ip()) || addr.port() == 0 {
            return Err(());
        }
        let key = Uuid::parse_str(key).map_err(|_| ())?;
        let socket = UdpSocket::bind("0.0.0.0:0").map_err(|_| ())?;
        socket.connect(addr).map_err(|_| ())?;
        socket.set_nonblocking(true).map_err(|_| ())?;
        let now = Instant::now();
        self.connection = Some(Connection::Guest {
            socket,
            key,
            nonce: Uuid::nil(),
            poll: now - Duration::from_secs(1),
            seen: now,
        });
        self.message = "Conectando à sala…".into();
        Ok(())
    }

    fn exchange(&mut self, state: Option<&Playback>) -> Option<Playback> {
        let mut buf = [0u8; 1536];
        match self.connection.as_mut()? {
            Connection::Host(socket, key) => {
                for _ in 0..16 {
                    let Ok((len, peer)) = socket.recv_from(&mut buf) else {
                        break;
                    };
                    if len != 32 || buf[..16] != key.as_bytes()[..] {
                        continue;
                    }
                    let mut packet = buf[16..32].to_vec();
                    if serde_json::to_writer(&mut packet, &state).is_ok()
                        && packet.len() < buf.len()
                    {
                        let _ = socket.send_to(&packet, peer);
                    }
                }
            }
            Connection::Guest {
                socket,
                key,
                nonce,
                poll,
                seen,
            } => {
                if seen.elapsed() > Duration::from_secs(12) {
                    self.connection = None;
                    self.pending = None;
                    self.message = "Conexão perdida. Confira a rede e entre novamente.".into();
                    return None;
                }
                let mut latest = None;
                for _ in 0..16 {
                    let Ok(len) = socket.recv(&mut buf) else {
                        break;
                    };
                    if nonce.is_nil() || len <= 16 || buf[..16] != nonce.as_bytes()[..] {
                        continue;
                    }
                    if let Ok(frame) = serde_json::from_slice::<Option<Playback>>(&buf[16..len]) {
                        *seen = Instant::now();
                        *nonce = Uuid::nil();
                        self.message = if frame.is_some() {
                            "Acompanhando o anfitrião."
                        } else {
                            "Aguardando uma faixa do YouTube."
                        }
                        .into();
                        latest = frame;
                        self.host_idle = latest.is_none();
                        if latest.is_none() {
                            self.pending = None;
                        }
                    }
                }
                if poll.elapsed() >= Duration::from_millis(900) {
                    *nonce = Uuid::new_v4();
                    let mut packet = [0; 32];
                    packet[..16].copy_from_slice(key.as_bytes());
                    packet[16..].copy_from_slice(nonce.as_bytes());
                    let _ = socket.send(&packet);
                    *poll = Instant::now();
                }
                return latest;
            }
        }
        None
    }
}

impl Desk {
    pub fn room_tick(&mut self) {
        if !self.v.room.active() {
            return;
        }
        if !self.is_ytm() {
            self.v.room = Room::default();
            return;
        }
        let state = self.local.now_playing.as_ref().and_then(|track| {
            let id = track
                .uri
                .strip_prefix("ytm:track:")
                .filter(|s| valid_id(s))?;
            Some(Playback {
                id: id.into(),
                title: track.title.chars().take(96).collect(),
                artist: track.artist_names.chars().take(96).collect(),
                duration: self.local.duration_ms,
                position: self.local.position_ms,
                playing: self.local.is_playing(),
            })
        });
        let update = self.v.room.exchange(state.as_ref());
        if std::mem::take(&mut self.v.room.host_idle) && state.is_some() && self.local.is_playing()
        {
            self.player.send(PlayerCommand::SetPaused(true));
        }
        let Some(frame) = update else {
            return;
        };
        if !valid_id(&frame.id) || frame.duration > 86_400_000 {
            return;
        }
        if state.as_ref().is_none_or(|s| s.id != frame.id) {
            if self.v.room.pending.as_ref().is_some_and(|(id, time)| {
                *id == frame.id && time.elapsed() < Duration::from_secs(10)
            }) {
                return;
            }
            self.v.room.pending = Some((frame.id.clone(), Instant::now()));
            let track = Track {
                uri: format!("ytm:track:{}", frame.id),
                title: frame.title,
                artist_names: frame.artist,
                duration_ms: frame.duration,
                playable: true,
                ..Default::default()
            };
            self.start("Ouvir junto", "", &[track], 0);
        } else if !self.local.audio_loading {
            self.v.room.pending = None;
            if self.local.position_ms.abs_diff(frame.position) > 1500 {
                self.player
                    .seek_ms(frame.position.min(self.local.duration_ms));
            }
            if self.local.is_playing() != frame.playing {
                self.player.send(PlayerCommand::SetPaused(!frame.playing));
            }
        }
    }

    pub fn room_controls(&mut self, ui: &mut Ui) {
        let area = row(ui, 38.);
        if pill(
            ui,
            "room-panel",
            area,
            "Ouvir junto",
            Some(Icon::Music),
            self.v.room.expanded,
        ) {
            self.v.room.expanded ^= true;
        }
        if !self.v.room.expanded {
            return;
        }
        let room = &mut self.v.room;
        if !room.active() {
            let area = row(ui, 38.);
            if pill(
                ui,
                "room-host",
                area,
                "Criar sala na rede local",
                None,
                false,
            ) && room.host().is_err()
            {
                room.message = "Não foi possível abrir a sala nesta rede.".into();
            }
            let area = row(ui, 38.);
            self.v.editing |= ui
                .in_rect("room-invite", area, |ui| {
                    ui.add(
                        TextEdit::new(&mut room.invite)
                            .hint("Cole o convite do Lume")
                            .width(area.width()),
                    )
                })
                .focused;
            let area = row(ui, 38.);
            if pill(ui, "room-join", area, "Entrar com convite", None, false)
                && room.join().is_err()
            {
                room.message = "Convite inválido ou rede indisponível.".into();
            }
        } else {
            if matches!(room.connection, Some(Connection::Host(..))) {
                let area = row(ui, 38.);
                if pill(ui, "room-copy", area, "Copiar convite", None, false) {
                    ui.ctx.copy_text(room.invite.clone());
                }
            }
            let area = row(ui, 38.);
            if pill(ui, "room-leave", area, "Sair da sala", None, false) {
                *room = Room::default();
            }
        }
        if !room.message.is_empty() {
            let area = row(ui, 34.);
            text(ui, area, &room.message, 13., Weight::Regular, MUTED);
        }
    }
}

#[test]
fn two_room_clients_exchange_track_and_pause_on_loopback() {
    let mut host = Room::default();
    host.host_at(Ipv4Addr::LOCALHOST).unwrap();
    let mut guest = Room {
        invite: host.invite.clone(),
        ..Default::default()
    };
    guest.join().unwrap();
    let state = Playback {
        id: "12345678901".into(),
        title: "Teste".into(),
        artist: String::new(),
        duration: 4000,
        position: 2000,
        playing: false,
    };
    guest.exchange(None);
    host.exchange(Some(&state));
    let received = guest.exchange(None).unwrap();
    assert_eq!(
        (received.id, received.position, received.playing),
        (state.id, 2000, false)
    );
}
