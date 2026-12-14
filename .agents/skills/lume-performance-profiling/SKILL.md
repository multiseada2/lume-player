---
name: lume-performance-profiling
description: >-
  Diagnostica e otimiza desempenho Android/Compose do Lume com Macrobenchmark,
  Baseline Profiles, Perfetto, JankStats, recomposição, alocação de memória,
  startup, listas, imagens, blur e serviços de áudio. Use sempre que houver
  travamentos, stutter, scroll lento, animação engasgando, cold start lento
  ou consumo excessivo de CPU/memória/bateria.
---

# Lume Performance Profiling

## Princípio

Nunca otimizar por palpite. Medir antes, formular hipótese, mudar uma causa, medir novamente e registrar o efeito. Não trocar toda a UI por elementos simples só para esconder o problema.

## Preparação

1. Ler `docs/SQUARE_REFERENCE_ANALYSIS.md` e `design.md`.
2. Ler as skills `lume-compose-design-system`, `lume-motion-design` e `lume-experience-qa`.
3. Mapear build variants, minSdk, Kotlin/Compose, services, flows e bibliotecas de efeitos.
4. Confirmar que o aparelho de teste e o build são adequados; debug não representa release.
5. Criar baseline dos resultados antes de qualquer alteração.

## Jornadas Macrobenchmark

Criar benchmarks para:
- cold startup;
- first launch / first meaningful frame;
- home render e load inicial;
- scroll de biblioteca com capas;
- busca e atualização dos resultados;
- troca de tabs;
- abrir e fechar mini-player/Now Playing;
- abrir settings, categoria, voltar;
- animações principais;
- tocar faixa local e abrir fila.

Métricas: `StartupTimingMetric`, `FrameTimingMetric`, percentis de frame (P50/P90/P95/P99), frame overrun, jank, duração de transição e, quando adequado, alocações/CPU/memória. Guardar dispositivos, versão Android, build variant, modo de compilação e número de iterações.

## Baseline Profile

Criar um gerador de Baseline Profile cobrindo os fluxos críticos. Não copiar literalmente a lista de regras do Square: nomes de classes, package e assinaturas precisam ser do Lume.

Incluir ProfileInstaller e verificar o profile dentro do APK/AAB. Testar `CompilationMode.None` vs `CompilationMode.Partial(BaselineProfileMode.Require)` no mesmo dispositivo. Comparar medianas e percentis, não uma única execução.

## Compose

- Isolar estado de posição de playback/Spectrum da árvore principal.
- Cachear transformações da fila e invalidar apenas quando ela mudar.
- Não reconstruir `MediaItem`, artwork models, listas ou mapas em cada tick.
- `LazyColumn/Row/Grid`: chaves estáveis e `contentType`.
- Preservar instâncias de listas/modelos quando nada mudou.
- Evitar classes instáveis/novas instâncias sem necessidade.
- Evitar `collectAsState` de flows de alta frequência em ancestrais de toda a tela.
- Preferir atualização de draw/layout com lambdas quando apropriado.
- Não introduzir `@Stable`/`@Immutable` sem contrato correto e medição.
- Não manter `InfiniteTransition` para telas invisíveis ou sem playback.
- Não atualizar o Spectrum a cada frame através de `MutableStateFlow` global.

## Glass e shaders

Implementar perfis:
- Full: shader/refraction/blur conforme suporte e visibilidade.
- Balanced: blur menor, menos camadas, sem shader caro em lists.
- Lite: superfície sólida/translúcida, sem blur/refraction.
- Auto: seleciona modo inicial com base em memória/recursos do dispositivo, permite override.

Restrições:
- Nunca blur em cada row de uma lista longa.
- Não usar `graphicsLayer` com offscreen em elementos que não precisam.
- Não animar parâmetros do shader em cada frame se o usuário não notar.
- Reutilizar superfícies/brushes/paths com `remember`.
- Garantir fallback sem glass que preserve composição e affordance.
- Recalcular modo somente quando configuração/perfil de dispositivo mudar, não a cada recomposição.

## Áudio e memória

- `Player.Listener` não deve reconstruir a fila a cada atualização de posição.
- Cachear `MediaItem`/`MediaItemData` por identidade/versão da queue.
- Usar uma única instância de Player gerenciada pelo service.
- Liberar ExoPlayer, Visualizer, efeitos, observers, coroutine jobs e conexões no lifecycle certo.
- Inicializar provedores externos de forma lazy.
- Não manter downloads de artwork e feeds ocultos ativos.
- Tratar buffers e cache com limites explícitos.

## Builds de desempenho

- Criar variant `dev` profileable, release-shaped e sem instrumentation de debug; manter debug para stepping/diagnóstico.
- Medir release minificado antes da distribuição.
- Não medir apenas em emulador.
- Separar custo de ART/JIT no primeiro uso de lentidão estrutural de runtime.
- Baseline Profile não substitui corrigir trabalho excessivo em Main Thread ou alocação por frame.

## Relatório obrigatório

Por cada bug:
- cenário de reprodução;
- métrica antes;
- hipótese;
- alteração;
- métrica depois;
- regressões verificadas;
- dispositivo/build usados.

Definition of Done: melhoria reproduzível sem regressão visual ou funcional; nenhuma alegação de “mais fluido” sem benchmark ou evidência observável.
