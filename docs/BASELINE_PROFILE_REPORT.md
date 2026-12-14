# Lume Player — Relatório de Baseline Profile & Macrobenchmark

> **Aviso de honestidade**: Este ambiente (VM Linux remota) não possui dispositivo Android físico nem emulador com aceleração KVM. Portanto, **nenhum benchmark foi executado em aparelho real** e nenhuma métrica de milissegundos do Lume foi inventada. Toda a infraestrutura foi criada, compilada e está pronta para execução pelo proprietário.

## O que foi implementado no Lume (v3.2.0)

1. **`androidx.profileinstaller:profileinstaller:1.4.1`** adicionado em `app/build.gradle.kts` para instalação automática de Baseline Profiles em dispositivos Android 9+.
2. **Manifest `<profileable android:shell="true" tools:targetApi="29" />`** adicionado em `app/src/main/AndroidManifest.xml` para permitir profiling e Macrobenchmark sem `debuggable=true`.
3. **Build types `dev` e `benchmark`** em `app/build.gradle.kts`:
   - `dev`: derivado de `release`, `isDebuggable = false`, `isMinifyEnabled = false`, assinado com debug fallback (permite testar fluidez release-like sem lentidão do modo debug).
   - `benchmark`: derivado de `release`, `isDebuggable = false`, compatível com `:benchmark`.
4. **Baseline Profile inicial próprio do Lume**: `app/src/main/baseline-prof.txt`, cobrindo classes hot de `com/joao/lume/**` (startup, `LumeAppRoot`, `LumeTheme`, `LiquidGlass`, telas principais, `PlaybackController`, `LumePlaybackService`, `MusicRepository`). **Nenhuma regra foi copiada do projeto Square.**
5. **Módulo `:benchmark` (`com.android.test`)**:
   - `benchmark/src/main/java/com/joao/lume/benchmark/StartupBenchmark.kt`: compara `CompilationMode.None()` vs `CompilationMode.Partial(BaselineProfileMode.Require)` com `StartupTimingMetric`.
   - `benchmark/src/main/java/com/joao/lume/benchmark/ScrollAndNavigationBenchmark.kt`: mede `FrameTimingMetric` em scroll, troca de abas e abertura/fechamento de Configurações.
   - `benchmark/src/main/java/com/joao/lume/benchmark/BaselineProfileGenerator.kt`: usa `BaselineProfileRule` para gerar um `baseline-prof.txt` capturado em aparelho real.

## Referência externa (não são números do Lume)
- Conforme documentado no projeto de referência Square (`docs/SQUARE_REFERENCE_ANALYSIS.md`), o próprio Square relatou redução de frame time P95 de 85 ms (43% janky) para 57 ms (28% janky) ao introduzir Baseline Profiles. **Esses valores pertencem exclusivamente ao Square, não ao Lume.**

## Comandos para executar no dispositivo real

```bash
# 1. Instalar build dev (release-like, sem overhead de debugger)
./gradlew :app:installDev

# 2. Forçar compilação AOT com o Baseline Profile instalado
adb shell cmd package compile -m speed-profile -f com.joao.lume

# 3. Rodar StartupBenchmark e ScrollAndNavigationBenchmark em dispositivo conectado
./gradlew :benchmark:connectedBenchmarkAndroidTest

# 4. Gerar novo Baseline Profile capturado do aparelho (requer dispositivo userdebug/root ou emulador API 33+)
./gradlew :benchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.joao.lume.benchmark.BaselineProfileGenerator
```

## Resultados em dispositivo real
- **Status**: Pendente de execução em aparelho físico pelo proprietário.
