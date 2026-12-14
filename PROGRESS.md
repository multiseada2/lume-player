# Lume Player — Progresso do Projeto

## Versão 3.1.1 (`feat/lume-v3.1`, `versionCode = 5`)

### Concluído e verificado (compilação + lint + 17/17 testes JVM)
- **Correção do fluxo de Spotify Client ID & Credenciais (`SecureTokenStore`, `LumeAppRoot`, `SettingsScreen`, `LumeViewModel`):**
  - Movido `LumeGlassToast` para o topo da pilha de camadas em `LumeAppRoot` (antes ficava encoberto por `SettingsScreen` e outros overlays, ocultando tanto confirmações quanto erros do Keystore).
  - Endurecido `SecureTokenStore` com recuperação automática de alias corrompido do Android Keystore, gravação síncrona (`commit()`) + verificação de releitura, sanitização de espaços/aspas, preview mascarado (`xxxx••••xxxx`) e exclusão de `lume_secure_tokens_v2.xml` no Android Auto Backup (`backup_rules.xml`, `data_extraction_rules.xml`).
  - Adicionado fallback seguro em `MODE_PRIVATE` exclusivamente para identificadores públicos não-secretos (OAuth PKCE `client_id` e Google CSE `cx`) caso o Keystore OEM falhe, mantendo tokens OAuth e API Keys estritamente criptografados em AES-256-GCM.
  - Em `SettingsScreen > Serviços e APIs`: exibição do Client ID salvo mascarado, botão de 1 toque para copiar `lume://spotify-callback`, opção **Salvar e conectar**, manutenção do campo preenchido em caso de erro e feedback diagnóstico imediato inline.
- **Spotify OAuth 2.0 PKCE + Web API 2026 (`SpotifyOAuthPkce`, `OfficialSpotifyController`, `SpotifyScreen`):**
  - Persistido o estado PKCE (`code_verifier` + `state` com TTL de 15 min) contra morte de processo em background durante o login no navegador.
  - Corrigido o parâmetro `limit` de `GET /v1/search` de `12` para `10` (limite máximo vigente no Personal Tier da Spotify Web API desde fevereiro de 2026).
  - Adicionado carregamento real de perfil (`GET /v1/me`), playlists (`GET /v1/me/playlists`) e músicas curtidas (`GET /v1/me/tracks`) na aba Spotify após concluir OAuth, além de mensagens de erro HTTP específicas (400/401/403/429).
- **Preparação para Release Assinado & Play Protect (`app/build.gradle.kts`, `proguard-rules.pro`, `docs/RELEASE_SIGNING.md`):**
  - Configurado `signingConfigs.release` opcional via `local.properties` ou variáveis de ambiente (`LUME_KEYSTORE_*`), bloqueado `*.jks`/`*.keystore`/`*.p12` no `.gitignore` e expandidas regras R8 para Kotlinx Serialization e Room.

### Verificação executada
- `testDebugUnitTest`: **17/17 testes JVM aprovados** (0 falhas, 0 erros).
- `lintDebug`: **0 erros**.
- `assembleDebug`: **BUILD SUCCESSFUL** (`LumePlayer-v3.1.1-debug.apk`).

---

## Versão 3.1.0 (`feat/lume-v3.1`)

### Concluído e verificado (compilação + testes JVM)
- **Navegação & Back Stack (`LumeNavigationState` + `LumeAppRoot`):**
  - Removidos retornos antecipados que desmontavam o `HorizontalPager`; aba ativa e scroll agora permanecem preservados ao abrir/fechar Configurações, Editor, Busca de Capas e Enriquecimento.
  - Estado `activeSettingsCategory` elevado ao `LumeViewModel` e `BackHandler` único em prioridade LIFO elimina fechamento acidental do app ao voltar de Configurações.
- **Sistema de Personalização 100% Conectado (`LumeSettings` + `LumeTheme` + `LiquidGlass`):**
  - Implementado `LocalLumeColors` com paleta AMOLED V3.1 (`#050506`, `#151619`, `#F3A35B`) e modo Claro Papel Quente aplicado em todas as telas.
  - Conectados `miniPlayerStyle` (3 modos reais), `nowPlayingStyle` (3 modos reais), `libraryLayout` (Lista/Grade), `glassOpacity` (lido em `LiquidGlass.kt`), `autoPlay` (em `LumePlaybackService`), `hapticsEnabled`, `defaultLibrarySectionName` e `defaultSleepTimerMinutes` (atalho no Now Playing).
  - Removidas opções mortas sem implementação da UI (`onHeadsetConnect`, `mediaButtonAction`) e adicionado botão **Restaurar padrões** + **Prévia ao vivo**.
- **Spectrum Global Configurável (`AudioSpectrumEngine` + `LumeSpectrum`):**
  - Disponível em Home, Biblioteca, Busca, Spotify, YouTube Music e Now Playing, com modos `BARS`, `WAVEFORM`, `DOTS` e `OFF`, intensidade, altura e visibilidade por tela.
  - Usa Media3 `Visualizer` quando permitido e fallback estimado honesto sem capturar áudio externo.
- **Serviços e APIs (`SettingsScreen` + `LumeViewModel` + `SecureTokenStore`):**
  - Guias passo a passo inline, mostrar/ocultar chave, status de configuração, botões **Salvar / Testar chave (HTTP real) / Remover** para Spotify, YouTube Data API v3 e Google CSE.
  - Análise técnica documentada do `Yigder/Prism` (commit `f2c5ff3f`, GPL-3.0, `NewPipeExtractor`) em `docs/INTEGRATIONS_V3_1.md`.
- **Rebrand Completo & Marca Vetorial (`design.md`):**
  - Símbolo vetorial `ic_lume_brand_mark.xml`, monocromático `ic_lume_notification.xml`, `LumeBrand.kt` (`LumeBrandMark`, `LumeWordmark`, `LumeArtworkPlaceholder`).
  - `YouTubeMusicScreen` unificada ao shell do Lume (removendo mini-player e pílula de espectro duplicados da captura anterior).
  - `SearchScreen` com separação por origem (Local / YouTube Music / Spotify) e `MetadataEditorScreen` com seção avançada recolhível.

### Pendente de verificação em aparelho físico / emulador Android
- Execução visual em aparelho físico (Dark AMOLED, Light Warm-Paper, telas estreitas, fontes ampliadas 1.3×, TalkBack).
- Teste ponta a ponta de áudio Media3 em background, Bluetooth, fones e `Visualizer` em hardware real.
- Teste ponta a ponta de OAuth Spotify (`lume://spotify-callback`) com credenciais do usuário, carregamento de `/v1/me`, `/v1/me/playlists`, `/v1/me/tracks` e escrita de tags com `MediaStore.createWriteRequest` no Android 11+.
- Geração de keystore permanente do proprietário e teste de `assembleRelease` assinado (ver `docs/RELEASE_SIGNING.md`).
