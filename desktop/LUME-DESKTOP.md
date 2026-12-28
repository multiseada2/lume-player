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

## Discord Rich Presence

Crie um aplicativo chamado **Lume** no [Discord Developer Portal](https://discord.com/developers/applications). Copie o **Application ID** e cole em **Configurações → Discord Rich Presence** no Lume. Para configurar o padrão das releases, defina a variável de repositório `LUME_DISCORD_CLIENT_ID` nas configurações do GitHub Actions. O Discord desktop precisa estar aberto e a exibição de atividade segue as configurações de privacidade da sua conta.

A atividade usa a capa, o título e o ícone do serviço em reprodução. Até configurar o ID do Lume, o app deixa o compartilhamento inativo.

## Conta do YouTube

No modo YouTube Music, **Configurações → Conta do YouTube Music** tem atalhos para sua biblioteca oficial e o YouTube normal. Ao abrir esses atalhos, entre com sua conta na página do Google. A disponibilidade de reprodução sem anúncios é definida pela sua assinatura no YouTube.

No início do YouTube Music, a aba **Vídeos** permite buscar, colar um link do YouTube ou abrir suas inscrições. Os vídeos abrem no player oficial do YouTube no navegador.

Para carregar suas playlists dentro do Lume, o responsável pelo build precisa cadastrar um cliente OAuth do tipo **Aplicativo para computador** e ativar a **YouTube Data API v3** no Google Cloud. Configure o JSON do cliente no ambiente com `LUME_GOOGLE_OAUTH_FILE`, ou use o segredo `LUME_GOOGLE_OAUTH_JSON` no GitHub Actions para o cliente desktop. O Lume então oferece **Entrar com o Google**, solicita acesso somente de leitura e guarda a sessão no dispositivo. O acesso cobre as playlists disponibilizadas pela API da conta.

## Abertura, saída e atualização

O cristal do Lume anima ao abrir e faz o movimento inverso ao sair. O X abre uma escolha entre sair, minimizar e cancelar. Reduzir movimento desativa a animação. No Windows, o Lume consulta automaticamente as releases de PC do projeto ao abrir e a cada seis horas enquanto a interface estiver ativa. O atualizador confere o checksum publicado antes de instalar.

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

## Candidata local 6.0.0

Na versão Windows, **YouTube → Lume Player** reúne Home, pesquisa, inscrições e vídeos do site oficial. **Entrar com Google** abre a página Google nesse perfil web do Lume. **Minhas playlists** abre a biblioteca do YouTube Music no mesmo perfil; **Sair** abre a saída Google. Não há importação de JSON ou cadastro de cliente Google pelo ouvinte.

O perfil WebView2 fica no diretório de dados `youtube-webview`, separado do navegador pessoal. O player reutiliza a janela ao navegar e a oculta ao sair da aba. A biblioteca autenticada também pode ser aberta no site oficial; favoritos e playlists locais do Lume continuam separados. A sessão criada no WebView do Lume é compartilhada com o backend do catálogo para carregar playlists e perfil na biblioteca nativa. Essa integração ainda precisa de validação real no Windows.

O Google pode recusar login incorporado. A entrada real, reinício e logout precisam ser validados em Windows antes da distribuição; não há contorno de bloqueio do provedor. Anúncios e disponibilidade seguem o serviço e a conta.

A autenticação Spotify permanece independente. O pacote proposto é `v6.0.0-pc.1`. Não houve publicação. Consulte os registros em `docs/lume/`.
