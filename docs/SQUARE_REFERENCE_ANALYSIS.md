# Análise Técnica de Referência — Square (`Lelonio/Square`)

**Repositório analisado:** `https://github.com/Lelonio/Square`  
**Commit inspecionado:** `bf6a0b72823a19c9666dd29ecd8340cbaf4823c2` (branch `master`, `12/12/2026`, `versionName = "2.13.0"`, `versionCode = 81`)  
**Revisado em:** `14/12/2026`  
**Arquivos inspecionados diretamente:** `README.md`, `docs/DEVELOPMENT.md`, `app/build.gradle.kts`, `gradle/libs.versions.toml`, `app/src/main/baseline-prof.txt`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/dev/lelonio/square/auth/SpotifyOAuth.kt`, `app/src/main/java/dev/lelonio/square/data/util/SpotifyLinkParser.kt` e `app/src/main/java/dev/lelonio/square/data/GlassStore.kt`.  
*(Nota de rigor: esta análise inspecionou os arquivos arquiteturais, de build, OAuth, parser de links e glass citados acima; não afirma revisão linha a linha de todos os arquivos do repositório.)*

---

## 1. Correção de Contexto do Proprietário

- O proprietário testou uma URL do Spotify no **Square** e confirmou que ela funcionou **lá**.
- O aplicativo que apresenta travamentos e lentidão no uso real é o **Square**.
- **Nenhum teste de URL/OAuth do Spotify é declarado como já validado em hardware físico no Lume** até que o proprietário execute e confirme no aparelho dele.
- **Objetivo desta atualização no Lume:** reproduzir a fluidez funcional de entrada de links Spotify, preview rico, setup guiado e acabamento coeso de Liquid Glass observados no Square, **eliminando as causas de travamento** do Square e mantendo 100% da identidade autoral **LUME** (preto AMOLED `#050506`, grafite `#151619`, âmbar `#F3A35B` e champagne `#F5D8B4`) dentro de integrações oficiais e seguras.

---

## 2. Arquitetura Documentada pelo Square

O `docs/DEVELOPMENT.md` do Square documenta a cadeia:

1. **UI Compose** → consome estado reativo sem manter relógio paralelo.
2. **`MediaController` / `MediaSession`** → ponte oficial do Android para notificação, tela de bloqueio, fones Bluetooth e controles de mídia.
3. **`PlaybackService`** → único dono do ciclo de vida do `Player`.
4. **Contrato `MusicBackend`** → abstrai catálogo e motor por origem:
   - *Spotify no Square:* `LibrespotPlayer` sobre `SimpleBasePlayer` (core nativo Rust via JNI + fallback `WebSdkService` com Web Playback SDK).
   - *YouTube Music no Square:* `ExoPlayer` + `YouTubeStreamResolver` (`NewPipeExtractor` anônimo + módulo vendored `innertube/` com cookie de sessão).

### O que o Lume adota conceitualmente (sem copiar protocolos proibidos)
- Um único `LumePlaybackService` proprietário do `ExoPlayer` e da `MediaSession`.
- Provedores desacoplados (`MusicProvider` + `MultiSourceMusicHub`) com `ProviderCapabilities` explícitas por fonte (`LOCAL`, `SPOTIFY`, `YOUTUBE_MUSIC`).
- Separação rigorosa entre **catálogo/metadados/preview**, **resolução paginada de playlist/álbum** e **entrega de áudio**.
- Estado de reprodução confirmado por eventos reais do `Player.Listener`, com `positionMs` em `StateFlow<Long>` isolado.

---

## 3. Diagnóstico Técnico: Por Que o Square Trava (e Como o Lume Evita)

### 3.1 Reconstrução de fila em ticks de estado (`getState()`)
- **No Square:** o `docs/DEVELOPMENT.md` alerta que `SimpleBasePlayer.getState()` roda a cada `invalidateState()`, inclusive em mudanças de posição; recriar dezenas/centenas de `MediaItemData` várias vezes por segundo gera pressão no GC e stutter audível. O Square precisou cachear a fila e invalidá-la apenas quando a fila muda.
- **No Lume:** auditamos `PlaybackController.kt` para:
  1. Manter `positionMs` em `StateFlow<Long>` isolado (lido apenas nas barras folha de progresso/scrubber).
  2. Cachear `MediaItem` por chave de versão da faixa e construir listas grandes fora da Main Thread (`Dispatchers.Default`).
  3. Evitar reconstruir a fila via `MediaController.getMediaItemAt()` quando apenas um favorito ou contador de `allTracks` muda no Room.

### 3.2 Custo contínuo de Shaders e Captura de Fundo do Liquid Glass
- **No Square:** o próprio `GlassStore.kt` documenta a principal causa de perda de quadros na UI:
  > *"Every glass surface in this app records the screen behind it and runs a chain of shaders over the recording — a saturation pass, a blur, and a lens that bends the edges... it is also the single most expensive thing the interface does: on the bottom bar alone it happens on every frame the bar is moving."*
- **No Lume:** além de restringir o vidro exclusivamente a cromos flutuantes (nunca em itens de lista), implementamos **Liquid Glass Adaptativo (`GlassQuality`)** com 4 perfis reais (`AUTO`, `FULL`, `BALANCED`, `LITE`) e eliminamos alocações por frame em `FlutedGlass.kt`, `DynamicMeshBackground.kt` e `LumeSpectrum.kt`.

### 3.3 Compilação ART / JIT em gestos frios e Baseline Profile
- **No Square:** `app/src/main/baseline-prof.txt` relata que, no aparelho do autor, o primeiro gesto a frio caía para **43% de frames descartados e P90 de 85 ms**, melhorando para **28% e P90 de 57 ms** após compilação AOT guiada por perfil *(números documentados pelo Square no hardware dele, citados apenas como referência histórica — não como promessa numérica automática para o Lume)*.
- **No Lume:** criamos `app/src/main/baseline-prof.txt` específico para os pacotes `com.joao.lume.**`, adicionamos `androidx.profileinstaller` para instalação automática do perfil pelo ART e criamos o módulo `:benchmark` (`Macrobenchmark` + `BaselineProfileRule`).

### 3.4 Medição em build `debug` vs build `dev` profileable
- **No Square:** `app/build.gradle.kts` define o buildType `dev` (`initWith(release)`, `isMinifyEnabled = false`), pois builds `debug` (`debuggable = true`) desativam otimizações do ART e mantêm instrumentação de depuração do Compose, distorcendo rolagem e animações.
- **No Lume:** adicionamos o buildType `dev` (formato de runtime equivalente a release sem o tempo de espera do R8) + `<profileable android:shell="true" />` para benchmarking fiel em aparelho físico.

---

## 4. Diferenciação Obrigatória dos 4 Tipos de URL/URI no Spotify

A inspeção de `SpotifyOAuth.kt`, `SpotifyLinkParser.kt` e `AndroidManifest.xml` do Square esclarece exatamente como funcionam os endereços e por que não devem ser misturados:

| Tipo de Endereço | Exemplo Real | Papel Técnico | Regra no Lume |
|---|---|---|---|
| **1. URL pública de conteúdo** | `https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=...` (ou `/album/`, `/playlist/`, `/artist/`, `/intl-pt/...`) | Link compartilhado por usuários em chats/navegador | Interceptado pelo Lume via `ACTION_VIEW`, `ACTION_SEND` (Compartilhar → Lume) ou colagem; parâmetros `?si=`/`utm_*` são removidos preservando o ID base62. |
| **2. Deep link nativo (`spotify:`)** | `spotify:track:4cOdK2wGLETKBW3PvgPWqT` | URI nativa de esquema `spotify:` | Suportado pelo `SpotifyLinkParser` e `<intent-filter>` do Lume para abrir preview/coleção. |
| **3. Redirect URI OAuth (cadastrada no Dashboard)** | No Lume: **`lume://spotify-callback`** *(No Square: `http://127.0.0.1:5588/login`)* | Endereço exato autorizado no Spotify Developer Dashboard para receber o retorno do login | **NUNCA copiar `http://127.0.0.1:5588/login` do Square para o Lume** (aquela porta loopback pertence ao `CLIENT_ID` interno do `librespot`/keymaster no Square). No Lume usa-se **`lume://spotify-callback`** cadastrada no app do próprio usuário (o Spotify aceita múltiplas Redirect URIs no mesmo app). |
| **4. Callback OAuth em tempo de execução** | `lume://spotify-callback?code=AQB...&state=xyz...` | Retorno único do navegador após o usuário aprovar o login PKCE | Recebido pela `MainActivity` (`singleTop`), validado contra `state` + `code_verifier` persistido e trocado por tokens criptografados no `SecureTokenStore`. Nunca é link de música. |

> **Nota sobre Android 12+ App Links (`open.spotify.com`):** como o próprio `AndroidManifest.xml` do Square documenta, apenas a própria Spotify pode hospedar `/.well-known/assetlinks.json` em `open.spotify.com`. Portanto, no Android 12+, links `https://open.spotify.com/...` entram no Lume de três formas transparentes:
> 1. **Compartilhar (`ACTION_SEND`) → Lume Player** a partir de qualquer app (funciona imediatamente sem configuração extra);
> 2. **Colar link dentro do Lume** (aba Spotify ou Ajuda e Tutoriais);
> 3. **Ativar `open.spotify.com` em Configurações do Android → Aplicativos → Lume → Abrir por padrão** (atalho direto incluído no tutorial do Lume).

---

## 5. Auditoria de Licenças, Termos de Uso e Portabilidade

Conforme verificado no `README.md` e `LICENSE` do Square (`bf6a0b72`):

| Componente no Square | Licença Declarada | Observação Jurídica / Técnica | Decisão no Lume |
|---|---|---|---|
| Repositório raiz `Lelonio/Square` | `GPL-3.0-or-later` | Copiar código-fonte exigiria licenciar o derivado sob GPL-3.0 e publicar todo o código correspondente | **Nenhum arquivo ou trecho de código copiado.** Reimplementação limpa em arquitetura própria do Lume. |
| `LyricsView.kt` (portado de *Spicy Lyrics*) | `AGPL-3.0` | Copyleft de rede estrito (Seção 13 GPL/AGPL) | **Não utilizado / não portado.** |
| `innertube/` (Metrolist) & `NewPipeExtractor` | `GPL-3.0` + endpoints privados do YouTube | Extração não oficial sujeita a bloqueios frequentes e violação dos Termos do YouTube | **Rejeitado.** Lume usa YouTube Data API v3 + oEmbed + App Links oficiais. |
| `librespot` + keymaster `CLIENT_ID` (`65b70807...`) | `MIT` (código), porém protocolo privado Spotify | O próprio README do Square declara: *"Square re-implements Spotify's protocol, which Spotify's Terms of Service forbid. It cannot be published on the Play Store."* | **Rejeitado.** Lume usa exclusivamente OAuth 2.0 PKCE oficial com o Client ID do usuário + Spotify Web API + oEmbed + App Links oficiais. |
| `dev.chrisbanes.haze` (já usado no Lume) | `Apache-2.0` | Compatível comercialmente e open-source | **Mantido**, aprimorado com perfis adaptativos `FULL` / `BALANCED` / `LITE` / `AUTO`. |

---

## 6. Síntese de Aplicação no Lume V3.1

1. **Performance primeiro:** `AppContainer` lazy, cache de `MediaItem` e fila, zero alocação de `Shader`/`Path`/`File` por frame, `LumeSpectrum` pausado em abas fora de foco, variante `dev` profileable, `BaselineProfile` próprio + `ProfileInstaller` e módulo `:benchmark`.
2. **Liquid Glass Adaptativo:** `AUTO`, `FULL`, `BALANCED` e `LITE` preservando hierarquia, contraste e identidade âmbar em qualquer faixa de hardware.
3. **Fluxo completo de links Spotify:** parser robusto (`open.spotify.com` e `spotify:`), `ACTION_VIEW` + `ACTION_SEND` + colagem rápida, tela de **Preview Spotify** (com fallback público via oEmbed oficial mesmo antes do OAuth e listagem completa paginada de álbum/playlist via Web API quando autenticado) + match opcional com faixas locais ou abertura no Spotify oficial.
4. **Central `Ajuda e tutoriais` nativa:** wizard Spotify em 10 etapas verificáveis, guia YouTube Music e slot configurável **"Assistir ao tutorial"** para URL futura de vídeo no YouTube sem URL/thumbnail fictícia.
