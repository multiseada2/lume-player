# Lume — Player de música Android (Etapa 1)

Nome de trabalho: **Lume** (placeholder, pode trocar). Package: `com.joao.lume`.
Brief completo em `PROMPT.md`; escopo desta etapa em `TASK.md`.

App nativo Kotlin + Jetpack Compose (minSdk 29, compile/targetSdk 36):
biblioteca offline via MediaStore, completar capas/artistas
(MusicBrainz + Cover Art Archive, reserva iTunes), tela "Tocando agora" com
fundo dinâmico sincronizado com a capa, pílula flutuante de liquid glass
(Haze + AGSL, vidro só no que flutua) com mini-player, reprodução local com
Media3/MediaSession, notificação de mídia + Live Updates (Android 16,
`setRequestPromotedOngoing` + `ProgressStyle`, com fallback), aba Spotify
com tela de conexão (módulo atrás de interface, stub honesto nesta etapa).

## APK de debug

`app/build/outputs/apk/debug/app-debug.apk` — compilado e assinado (debug),
pronto para instalar no Galaxy S25 Ultra e testar.

## O que falta do Joao: client ID do Spotify

O Spotify dentro do app usa o App Remote SDK, que exige um client ID criado
na conta do próprio Joao (ninguém pode criar por ele):

1. Entrar em https://developer.spotify.com/dashboard com a conta Spotify.
2. Criar um app (nome qualquer, ex.: "Lume").
3. Copiar o **Client ID**.
4. Colar em `local.properties` nesta pasta: `spotify.client.id=SEU_CLIENT_ID`
   (veja `local.properties.example`). Nunca commitar esse arquivo.
5. Gerar um novo build. Requisitos no aparelho: **Spotify Premium** e o app
   oficial do Spotify instalado e logado.

Na próxima etapa, com o client ID em mãos, o AAR oficial do App Remote SDK e
o fluxo OAuth PKCE são vinculados ao `SpotifyController` (hoje stub).

## Como compilar nesta VM (receita que funciona)

Processos Java não têm rede nesta VM (socket interceptado: daemon do Gradle,
worker daemon e downloads Java falham). Por isso:

- JDK 17 em `~/.local/jdk17`, Android SDK em `~/.local/android-sdk`
  (platform 36, build-tools 36.0.0), instalados via curl.
- Dependências pré-baixadas via curl para `local-maven/` (repo Maven local,
  ~1,5 GB) com `fetch-deps.py` / `fetch-more.py`; o Gradle roda `--offline`.
- Gradle roda **no mesmo processo** (sem daemon): o `GRADLE_OPTS` precisa
  casar exatamente com os `org.gradle.jvmargs` do `gradle.properties`,
  senão ele forka um daemon que não conecta.
- `compileDebugJavaWithJavac` está desabilitado (worker daemon não conecta);
  o único Java é o `BuildConfig.java`, compilado manualmente com `javac`
  para `app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes`.
  Se o BuildConfig mudar, recompilar esse arquivo na mão.

Comando de build:

```bash
JAVA_HOME=~/.local/jdk17 ANDROID_HOME=~/.local/android-sdk \
GRADLE_USER_HOME=/home/hatch/.gradle \
GRADLE_OPTS="-XX:MaxMetaspaceSize=384m -XX:+HeapDumpOnOutOfMemoryError -Xms256m -Xmx1024m -Dfile.encoding=US-ASCII -Duser.country=US -Duser.language=en" \
~/.gradle/wrapper/dists/gradle-8.13-bin/5xuhj0ry160q40clulazy9h7d/gradle-8.13/bin/gradle \
  :app:assembleDebug --no-daemon --offline --console=plain
```

Fora desta VM (PC normal com Android Studio), o projeto compila do jeito
padrão: `./gradlew :app:assembleDebug` com internet. Nesse caso, reativar a
task `compileDebugJavaWithJavac` em `app/build.gradle.kts` (remover
`enabled = false`) e o `local-maven` pode ser apagado.

## Fora desta etapa

Letras sincronizadas (LRCLIB), widget Glance, temporizador de sono,
equalizador, crossfade: só contratos em `future/Stage2Contracts.kt`.
