# Lume Desktop (PC)

Versão nativa para desktop do **Lume Player** escrita em Rust (`rust-glass` GPU Liquid Glass + layout Spotify), unificando **Spotify** e **YouTube Music** sob a mesma interface, motor de áudio, equalizador, spectrum e letras sincronizadas.

## Português (Brasil)

Na primeira vez que você abre o Lume Desktop, ele usa o português do Brasil se o idioma do sistema for português. Para trocar em uma instalação existente, abra **Settings → Language → Português (Brasil)**. A escolha fica salva. Spotify e YouTube Music recebem o idioma da interface ao carregar o catálogo.

## Arquitetura
- **Interface unificada (`crates/rustify`)**: baseada no [Rustify](https://github.com/Davidonchik/rustify), com alternador **Spotify ↔ YouTube** tanto no visual **Liquid Glass** quanto no visual **Spotify**, mantendo 100% do mesmo design nos dois serviços.
- **Backend YouTube Music (`crates/rustify-core/src/ytm`)**: portado do [ytm-rs (Aeri)](https://github.com/grapedjuice/ytm-rs) e mapeado diretamente nos tipos de catálogo do `rustify-core` (`HomeData`, `SearchData`, `BrowseCard`, `AlbumPage`, `PlaylistPage`, `ArtistPage`, `Track`, `Lyrics`).
- **Áudio e fila por serviço (`crates/rustify-audio`, `crates/rustify-player`)**:
  - Decodificação nativa de AAC/fMP4 e HLS ADTS no mesmo pipeline Symphonia do Spotify (com Equalizador, efeitos, Spectrum e cache em disco).
  - Filas, faixa atual e posição salvas e restauradas de forma independente ao alternar entre Spotify e YouTube Music.

## Discord Rich Presence (ADL)

1. Crie um aplicativo chamado **ADL** no [Discord Developer Portal](https://discord.com/developers/applications) e copie o **Application ID**.
2. Defina `LUME_DISCORD_CLIENT_ID` com esse ID. Para gerar o executável de release com ADL, use uma variável de repositório com esse nome em **GitHub → Settings → Secrets and variables → Actions → Variables**. Para compilações locais ou para testar uma instalação, use a variável de ambiente. Sem um ID configurado, o app usa o aplicativo legado do Rustify.
3. Abra o Discord desktop. No Lume, habilite **Configurações → Discord Rich Presence → Compartilhar atividade de reprodução**. A visibilidade segue as configurações de privacidade do Discord.

O Discord recebe a capa, o ícone da fonte, o título e o artista ou canal. Durante a pausa, o progresso some e a faixa recebe o indicador de pausa. O progresso volta ao retomar. Para testar a configuração no PowerShell, execute `$env:LUME_DISCORD_CLIENT_ID = "SEU_APPLICATION_ID"` antes de iniciar o Lume no mesmo terminal.

## Alterações inspiradas no Aeri

As seções de faixas na tela inicial usam linhas compactas com capa e artista. Álbuns e playlists têm busca por título, artista e álbum na lista. O atalho **F5** atualiza a página atual. O seletor de serviço fica acessível nos dois temas, inclusive em janelas estreitas. O Lume restaura a página, a fila e a posição de cada serviço ao voltar para ele. A página **Recentes** no YouTube Music mostra o histórico local de reprodução do Lume.

## Capa, letras e clipes

Nos temas Liquid Glass e Spotify, a capa da faixa inspira o destaque dos controles e a iluminação de fundo. Em **Configurações → Aparência → Animação do fundo**, escolha **Parado**, **Flutuar** ou **Pulsar**. Reduzir movimento e o modo de economia deixam o brilho estático.

Abra **Letras** nos controles de reprodução para acompanhar as letras disponíveis do Spotify e do YouTube Music. Quando o catálogo identificar um clipe do YouTube Music, use **Assistir no YouTube** na página da faixa ou no menu de reprodução. O clipe abre no navegador padrão.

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
