# Lume Player V2 — Auditoria de Performance e Resultados Medidos

## 1. Gargalos Identificados na V1 e Correções Aplicadas na V2

| # | Gargalo na V1 | Correção na V2 | Arquivo |
|---|---|---|---|
| 1 | **Recomposições a cada 250ms na raiz**: `PlaybackController` atualizava `PlaybackState.positionMs` no estado monolítico coletado em `LumeAppRoot`. | `positionMs` separado em `StateFlow<Long>` dedicado, coletado **apenas** por `LiveNowPlayingScrubber`, `LumeMiniPlayer` e `YouTubeMusicScreen`. | `PlaybackController.kt`, `LumeAppRoot.kt`, `NowPlayingScreen.kt`, `FloatingNavigationChrome.kt` |
| 2 | **`staticCompositionLocalOf` para paleta animada**: `LocalDynamicPalette` forçava recomposição de toda a árvore em cada frame da transição de 820ms. | Migrado para `compositionLocalOf` — apenas composables que leem `LocalDynamicPalette` recompõem. | `LumeTheme.kt` |
| 3 | **Disk I/O síncrono na Main Thread**: `Track.effectiveArtworkModel` e `Track.metadataIssues` chamavam `File.exists()` / `File.length()` em cada binding de `LazyColumn`. | Pré-validação em `Dispatchers.Default` (`hasValidEnrichedCover` + `precomputedMetadataIssues`) durante o merge do Room. | `MusicModels.kt`, `MusicRepository.kt` |
| 4 | **`SubcomposeAsyncImage` em listas**: subcomposição pesada em cada linha rolável e capas sem teto de resolução. | Substituído por `AsyncImage` com `ImageRequest.size(decodeSizePx)` explícito (`192–384px` em listas/cards). | `MicroInteractions.kt` |
| 5 | **Fluxos pesados na Main Thread + `combine` duplicado**: `tracks` era recalculado 3x e sorting/grouping/busca rodavam na Main Thread. | `flowOn(Dispatchers.Default)` + `shareIn(WhileSubscribed(5000), replay = 1)` + `debounce(180ms)` na busca. | `MusicRepository.kt`, `LumeViewModel.kt` |
| 6 | **Cold-start bloqueado por scan do MediaStore**: tela vazia até concluir scan + inspeção de capas. | Cache instantâneo em Room (`cached_local_tracks`) exibido antes do scan em background + atualização incremental por faixa ao editar metadados (sem re-escanear). | `LumeEntities.kt`, `LumeDao.kt`, `MusicRepository.kt` |
| 7 | **Listas longas sem carregamento incremental**. | Paginação incremental na aba Músicas (janelas de 80 itens com expansão automática ao rolar). | `LibraryScreen.kt` |
| 8 | **Recomposições por frame em `DynamicMeshBackground`**. | Leitura do `phaseState.value` movida para dentro de `drawBehind` (0 recomposições por frame). | `DynamicMeshBackground.kt` |
| 9 | **Rebuild de fila em todo evento do ExoPlayer** + `@Transaction` ausente no histórico + falta de índices em `playback_history`. | Diff de `mediaId` na fila, `@Transaction` em `recordPlaybackTransaction` e índices em `playback_history(trackId, playedAt)`. | `PlaybackController.kt`, `LumeDao.kt`, `LumeEntities.kt` |

## 2. Medições Reais (Benchmark JVM — 2.000 faixas)

Executado via `testDebugUnitTest` (`LibraryPerformanceBenchmarkTest`):

- **Resolução de capa por faixa (2.000 faixas)**:
  - V1 (`File.exists()` + `length()`): **4,11 ms** (+ 2.000 syscalls `stat` síncronos na Main Thread)
  - V2 (flag pré-validada zero-I/O): **0,225 ms** (**18,2× mais rápido**, zero disk I/O na Main Thread)
- **Ordenação por artista/álbum/faixa (2.000 faixas)**: **46,61 ms** (executado 100% em `Dispatchers.Default`)
- **Agrupamento de álbuns (2.000 faixas → 400 pares álbum/artista)**: **14,08 ms** (executado 100% em `Dispatchers.Default`)

## 3. Verificação Pendente em Aparelho Real (Honesto)

- Os testes unitários (7/7), benchmark JVM, compilação KSP/Room v2 e empacotamento do APK debug (`app/build/outputs/apk/debug/app-debug.apk`, 69 MB, `2.0.0`) foram executados e validados nesta VM.
- Testes em aparelho Android real (MediaStore Scoped Storage write/delete dialog, Android 16 Live Updates, Android Keystore hardware-backed, Macrobenchmark/Perfetto de cold-start e jank em tela 120Hz) devem ser executados ao instalar o APK no dispositivo físico.
