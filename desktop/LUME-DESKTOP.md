# Lume Desktop (PC)

Versão nativa para desktop do **Lume Player** escrita em Rust (`rust-glass` GPU Liquid Glass + layout Spotify), unificando **Spotify** e **YouTube Music** sob a mesma interface, motor de áudio, equalizador, spectrum e letras sincronizadas.

## Arquitetura
- **Interface unificada (`crates/rustify`)**: baseada no [Rustify](https://github.com/Davidonchik/rustify), com alternador **Spotify ↔ YouTube** tanto no visual **Liquid Glass** quanto no visual **Spotify**, mantendo 100% do mesmo design nos dois serviços.
- **Backend YouTube Music (`crates/rustify-core/src/ytm`)**: portado do [ytm-rs (Aeri)](https://github.com/grapedjuice/ytm-rs) e mapeado diretamente nos tipos de catálogo do `rustify-core` (`HomeData`, `SearchData`, `BrowseCard`, `AlbumPage`, `PlaylistPage`, `ArtistPage`, `Track`, `Lyrics`).
- **Áudio e fila por serviço (`crates/rustify-audio`, `crates/rustify-player`)**:
  - Decodificação nativa de AAC/fMP4 e HLS ADTS no mesmo pipeline Symphonia do Spotify (com Equalizador, efeitos, Spectrum e cache em disco).
  - Filas, faixa atual e posição salvas e restauradas de forma independente ao alternar entre Spotify e YouTube Music.

## Como compilar no Windows

Requisitos: [Rust](https://rustup.rs/) (toolchain MSVC 64-bit).

```powershell
cd desktop
cargo build --release -p rustify
.\target\release\Rustify.exe
```

## Como compilar no Linux

```sh
sudo apt install build-essential pkg-config libasound2-dev libssl-dev \
  libxkbcommon-dev libwayland-dev libx11-dev libvulkan-dev libzstd-dev zlib1g-dev
cd desktop
cargo build --release -p rustify
./target/release/Rustify
```

## Créditos e licenças
- Interface Liquid Glass e cliente Spotify: [Davidonchik/rustify](https://github.com/Davidonchik/rustify) (MIT).
- Transporte InnerTube e lógica YouTube Music: [grapedjuice/ytm-rs](https://github.com/grapedjuice/ytm-rs) (GPL-3.0).
