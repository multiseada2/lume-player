# Lume Player — Auditoria de Performance e Anti-Stutter (v3.2.0)

> **Transparência obrigatória**: todas as otimizações abaixo foram implementadas e verificadas por inspeção estática, build Gradle e testes unitários JVM. **Nenhum dispositivo Android real ou emulador estava conectado nesta VM**, portanto medições de `FrameTimingMetric` / `StartupTimingMetric` em aparelho real estão marcadas como **Pendentes no dispositivo** com comandos prontos em `docs/BASELINE_PROFILE_REPORT.md`.

## Gargalos identificados e corrigidos

### 1. Reconstrução completa de fila e criação de `MediaItem` na Main Thread
- **Cenário**: iniciar reprodução de lista grande (`playTracks`), restaurar sessão (`prepareWithoutPlaying`) ou receber atualizações do Room/MediaStore (`updateLibrarySnapshot`).
- **Antes**: `PlaybackController.updateLibrarySnapshot()` chamava `syncFromController(it, forceQueueRebuild = true)` em toda emissão da biblioteca, iterando toda a fila via `getMediaItemAt(i)`. `playTracks()` e `prepareWithoutPlaying()` mapeavam todas as faixas para `MediaItem` (incluindo `File(enrichedCoverPath)`) na `Dispatchers.Main.immediate`.
- **Hipótese**: em bibliotecas médias/grandes, reconstruir `MediaItem` + `File`/`Uri` na Main Thread durante navegação causa frame drops (>16.6 ms).
- **Mudança aplicada** (`PlaybackController.kt`):
  - Adicionado cache LRU sincronizado `mediaItemCache` (até 2048 entradas) por chave de metadados/capa.
  - Mapeamento `tracks.map { it.toMediaItemCached() }` movido para `withContext(Dispatchers.Default)` em `playTracks()` e `prepareWithoutPlaying()`.
  - `updateLibrarySnapshot()` agora verifica se algum ID realmente presente na fila atual mudou antes de disparar `syncFromController(forceQueueRebuild = true)`.
- **Depois (estático/unitário)**: zero alocação repetida de `File`/`Uri` na Main Thread para faixas em cache; zero rebuild de fila em atualizações de faixas fora da fila.
- **Dispositivo / Build**: medição de frame time em aparelho real **pendente** (usar `dev` / `benchmark` build).

### 2. Alocação por frame de `RuntimeShader` e `Brush` no Fluted Glass
- **Cenário**: renderização de `FlutedGlassArtworkHero`.
- **Antes**: `FlutedGlass.kt` instanciava `RuntimeShader(FLUTED_GLASS_AGSL)` dentro de `graphicsLayer {}` a cada redesenho e criava um `Brush.horizontalGradient` por coluna (rib) dentro de `Canvas`.
- **Mudança aplicada** (`FlutedGlass.kt`):
  - `RuntimeShader` memorizado via `remember(glassQuality)`.
  - Colunas ópticas cacheadas uma única vez por tamanho de layout via `Modifier.drawWithCache`.
  - Adaptação automática a `LocalGlassQuality` (`LITE` sem blur/shader, `BALANCED` blur leve sem AGSL, `FULL` blur + AGSL).

### 3. Alocação por frame de 3 `Brush.radialGradient` no `DynamicMeshBackground`
- **Cenário**: tela Now Playing tocando em modo Imersivo.
- **Antes**: `DynamicMeshBackground.kt` criava 3 objetos `Brush.radialGradient` por frame dentro de `drawBehind` enquanto o `InfiniteTransition` rodava.
- **Mudança aplicada** (`DynamicMeshBackground.kt`):
  - Pré-construção dos 3 `Brush` radiais centrados em `Offset.Zero` uma única vez em `drawWithCache`, deslocados por frame com `translate(left, top)` — **zero alocações de Brush por frame**.
  - `LITE`: renderiza apenas o gradiente vertical estático. `BALANCED`: orbes estáticos sem loop infinito. `FULL`: drift suave quando tocando e sem Redução de Movimento.

### 4. `LumeSpectrum` alocando `Path()` por frame e animando fora de foco
- **Cenário**: modo `WAVEFORM` e abas pré-compostas no `HorizontalPager` (`beyondViewportPageCount = 1`).
- **Antes**: `Path()` era alocado em cada frame no modo `WAVEFORM`, e instâncias offscreen continuavam animando.
- **Mudança aplicada** (`LumeSpectrum.kt`):
  - `remember { Path() }` reutilizado com `waveformPath.rewind()`.
  - Parâmetro `isVisible: Boolean = true` para pausar `InfiniteTransition` e registro de `AudioSpectrumEngine` quando o componente está fora de foco.

### 5. Inicialização eager no `AppContainer` durante Cold Start
- **Cenário**: `LumeApplication.onCreate()`.
- **Antes**: `AppContainer` instanciava imediatamente `OkHttpClient`, `ImageLoader`, `MetadataEnrichmentClient`, `AudioTagWriter`, `ArtworkSearchClient`, `LumeBackupManager`, `OfficialSpotifyController`, `YouTubeMusicProvider`, `StorageManagerHelper` no `onCreate`.
- **Mudança aplicada** (`AppContainer.kt`):
  - Dependências convertidas para `by lazy`, adiando inicialização de clientes de rede, backup, tags e provedores até o primeiro uso real.

## Checklist de QA em Dispositivo Real (pendente para o dono)
- [ ] Cold start em build `dev` e `benchmark` (sem debugger).
- [ ] Scroll rápido em Biblioteca com 500+ faixas locais (modos `FULL`, `BALANCED` e `LITE`).
- [ ] Troca rápida entre abas no `HorizontalPager` durante reprodução com Spectrum ativo.
- [ ] Abrir/fechar Now Playing e Configurações preservando aba e posição de scroll.
- [ ] Abrir links `open.spotify.com` (track, album, playlist, artist) com e sem OAuth PKCE.
- [ ] Compartilhar link do Spotify e do YouTube via `ACTION_SEND`.
- [ ] Executar `:benchmark:connectedBenchmarkAndroidTest` e registrar P50/P90/P95/P99 reais.
