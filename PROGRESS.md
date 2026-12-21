## Lume 5.0.0 · Android 88

Fila com janela móvel, isolamento de Connect, recuperação do SDK, controle de sessão, ajustes de vidro, letras, biblioteca e 359 traduções. Adicionados CI Android na raiz e verificação do certificado antes da publicação. Passaram 117 testes JVM, verificação JS, assembleDev e lintDev. Ver [notas](docs/lume/RELEASE.md) e [limites dos ensaios](android/docs/LUME5_PLAN.md).

## Android · 4.0.0-square05 · 20 de dezembro de 2026

Revisão 87 para Android ARM64. Transição mais simples para a capa estática, reaproveitamento da fila nos players Spotify, avanço direto quando o SDK confirma a fila e intervalo menor entre comandos no Soloist. APK dev ARM64 assinado e instalado sobre a revisão 86. No emulador, a mediana por quadro entre Efeitos e Capa ficou em 69–81 ms, contra 150 ms na 86. Ainda há atrasos. Conferimos a fila e dois avanços seguidos no YouTube Music. Os 113 testes unitários e a verificação isolada de envio no player web passaram. Lint continua com 58 erros de tradução. A latência com conta Spotify, o áudio e o desempenho físico em aparelhos básicos e de 120 Hz seguem sem medição. [Notas e resultados](docs/lume/RELEASE.md).

# PROGRESS — Etapa 1 (2026-12-13/14)

## Feito

- Projeto gerado pelo AntiGravity com o modelo `gemini-4-neon-xhigh`
  (Gemini 4 mais forte disponível no `agy`), a partir de `PROMPT.md` + `TASK.md`,
  com as skills globais do Joao visíveis em `~/.gemini/config/skills/`
  (335 skills copiadas pelo outro agente; design e android conferidas).
- Código: 33 arquivos Kotlin, ~8.400 linhas.
  - Biblioteca offline via MediaStore (músicas, álbuns, artistas, busca local),
    tela de permissão guiada.
  - Completar capas/artistas: detecção do que falta, MusicBrainz + Cover Art
    Archive, reserva iTunes, prévia antes de aplicar, cache em Room.
  - "Tocando agora" com fundo dinâmico pela capa (Palette + degradê animado,
    regra 60-30-10, base AMOLED preto).
  - Pílula flutuante de liquid glass (Haze + AGSL) com mini-player; vidro só
    nos elementos flutuantes. Abas Início, Biblioteca, Spotify, Busca.
  - Reprodução local Media3 (ExoPlayer + MediaSessionService), fila,
    embaralhar, repetir, favorito.
  - Notificação de mídia + Live Updates Android 16 (promoted ongoing +
    ProgressStyle, guarda de versão, fallback).
  - Spotify atrás de interface `SpotifyController` com stub honesto e tela de
    conexão (Premium + app oficial); client ID via `local.properties`,
    vazio por padrão, nenhuma credencial inventada.
- Toolchain instalada em espaço do usuário: JDK 17 (`~/.local/jdk17`),
  Android SDK platform 36 + build-tools 36 (`~/.local/android-sdk`).
- **APK de debug compilado e assinado**: `app/build/outputs/apk/debug/app-debug.apk`
  (70.800.839 bytes), `com.joao.lume` 0.1.0, minSdk 29, target/compileSdk 36,
  permissões conferidas via `aapt2 dump badging`, assinatura verificada.

## Ambiente (por que o build foi assim)

- Java não tem rede nesta VM: socket de processo Java é interceptado
  (daemon/worker do Gradle não conectam; download via Java recebe texto de
  negação). Gemini gerou o código e passou o tempo restante lutando com o
  daemon; a compilação foi concluída fora do AntiGravity com:
  dependências pré-baixadas via curl para `local-maven/` (~1,5 GB, 1.900+
  módulos), Gradle offline no mesmo processo (GRADLE_OPTS casando com
  `org.gradle.jvmargs`), javac do BuildConfig manual, heap de 1024m
  (512m deu OOM no D8; 1536m foi morto por OOM da VM compartilhada).
- Restarts do runtime interromperam o `agy` e builds algumas vezes; tudo foi
  retomado de checkpoints verificados, sem retrabalho de código.

## Não verificado (honesto)

- **Nada foi testado em aparelho real nem emulador** (emulador indisponível
  nesta VM). Sem prints das telas: não há `@Preview` no código e renderizar
  preview exigiria dependências novas + outro build longo.
- Live Updates/Now Bar, fundo dinâmico, vidro, MediaStore e completar capas
  só foram conferidos por leitura de código e compilação.
- Warnings de compilação: ícones `QueueMusic`/`PlaylistAdd` depreciados,
  `FlowPreview` sem opt-in, `UnstableApi` do Media3. Nada bloqueante.

## Falta / próximos passos

1. Joao instalar o APK no S25 Ultra e aprovar o visual (prints dele).
2. Joao criar o client ID no Spotify Developer e colocar em
   `local.properties` (passo a passo no README) para a etapa do App Remote.
3. Etapa 2: Spotify real (App Remote + OAuth PKCE + Web API), letras LRCLIB,
   widget Glance, temporizador de sono, equalizador, crossfade.
4. Decidir nome final do app (hoje "Lume", placeholder).
