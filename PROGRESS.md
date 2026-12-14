# Lume Player — Progresso do Projeto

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
- Teste ponta a ponta de OAuth Spotify (`lume://spotify-callback`) e escrita de tags com `MediaStore.createWriteRequest` no Android 11+.
