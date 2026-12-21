# Lume 5.0 · Auditoria e plano incremental para Android

## Estado da entrega 5.0.0 · revisão 88

O restante deste documento registra o diagnóstico da revisão 87. A implementação da 88 preserva pacote, IDs, dados e assinatura. Confira [notas e hash do APK](../../docs/lume/RELEASE.md).

- A janela de persistência foi aplicada antes de materializar a timeline e ao salvar o estado. Repeti o ensaio JVM com as classes reais e preferências em memória. As faixas 200, 201 e 251 voltaram em 43 s com o índice correto. A permutação explícita reteve 300 itens. A leitura do Spotify ficou vazia. Isso não substitui matar o processo em telefone real.
- Implementados o descarte de controladores atrasados, isolamento de Connect, liberação do motor estacionado, restrições de comandos e de retomada de fones e validação após reconexão. O teste JS cobre rejeição explícita do avanço. Há marcadores de diagnóstico para os comandos. A suíte passou com 117 testes. As 58 chaves de tradução deixaram de produzir erros. Revisão linguística humana pendente.
- Emulador API 37 com renderização por software. A atualização da 87 para a primeira compilação 88 manteve a faixa em pausa de 6.373 para 6.379 ms. Dois avanços separados por 300 ms atualizaram a fila. A letra mudou ao avançar. Na compilação final, a troca YouTube → Spotify sem login → YouTube recuperou a sessão pausada. A faixa anterior entrou em reprodução. Em três rodadas de quatro alternâncias Capa/Efeitos com “Azul da Cor do Mar” pausada, gfxinfo registrou medianas de 73, 73 e 77 ms, p95 de 113, 101 e 101 ms e 73/82, 79/103 e 80/101 quadros atrasados. Música e condições diferentes da medição antiga impedem atribuir ganho de desempenho.
- Permanecem abertos os critérios que exigem conta Spotify e dispositivo real, os 30 ensaios por motor, testes instrumentados de rotação e encerramento, perfis de consumo, navegação com TalkBack e fontes ampliadas, revisão de permissões e reindexação offline em hardware, revisão dos avisos e validação contínua do novo CI. O APK mantém a assinatura Android Debug da distribuição anterior.

Base auditada [4.0.0-square05, revisão 87](https://github.com/multiseada2/lume-player/tree/8696a86428e7f3873939525e13fed6ae730a116d/android). O projeto ativo fica em `android/`. Os caminhos Kotlin abaixo partem de [app/src/main/java/dev/lelonio/square](../app/src/main/java/dev/lelonio/square). A pasta `app/` da raiz é legada.

**Primeira entrega recomendada — preservar a faixa atual em filas com mais de 200 músicas.** A perda de identidade foi reproduzida no código da versão publicada. Ela independe de login, rede e taxa de atualização. A correção pode ser testada sem alterar o formato salvo.

A auditoria produziu somente este plano. Preservar a base Square 2.13.1, a GPL-3.0 e os créditos. Manter pacote, certificado, IDs de mídia, dados existentes e estado de navegação. Não trocar motores nem reescrever as três classes maiores com base na contagem de linhas.

## Como uma faixa chega ao usuário

| Etapa | Implementação observada | O que precisa continuar verdadeiro |
| --- | --- | --- |
| Seleção e tela | `ui/SquareApp.kt:572–589,1104` filtra Spotify Connect por fonte e reage à mudança de catálogo. `ui/MainViewModel.kt:1028–1072,1211–1244,2383–2404` atualiza dispositivos, transfere reprodução e seleciona histórico. | A lista de músicas e o login não comprovam que há áudio. O comando deve atingir a sessão exibida. |
| Sessão Android | `ui/MainActivity.kt:351–379` cria um controlador assíncrono. `playback/PlaybackService.kt:466–487,1448–1462,1603–1625` mantém uma MediaLibrarySession e substitui o player sob mutex. `playback/MediaBrowseTree.kt:84–89,205–225,607` recebe retomada, comandos e itens. | A mudança de motor mantém a sessão e atualiza fila, capa e destino dos botões do sistema. Não criar player por tela. |
| Arquivos locais | `playback/PlaybackService.kt:1024–1065,1296–1304` escolhe LOCAL por URI. `playback/LocalPlayerFactory.kt:26–65` usa ExoPlayer com foco, pausa ao perder a saída e alvo de pré-carga de 2 s. | Arquivos disponíveis devem tocar em modo avião. Uma URI local pode pertencer à fila de qualquer catálogo. |
| YouTube Music | `backend/youtube/YouTubePlayerFactory.kt:32–100,136–163,187,540` monta a fonte Media3, o mixer, a transição e a recuperação. `playback/PlaybackPolicy.kt:19` define alvos de 4 s, 1,5 s sob restrição ou zero com economia de rede/energia conforme o perfil avaliado. | Alvo de pré-carga não comprova áudio já armazenado. Validar rede instável, retomada e recuperação sem repetir a faixa. |
| Spotify | `playback/PlaybackService.kt:1010–1065,1364–1378,1519–1586` coordena Librespot, Soloist, web e vídeo. O serviço pode manter Librespot estacionado. Connect pode indicar outro aparelho como saída. | Distinguir dispositivo remoto, catálogo e áudio local. Os motores administram o áudio do Spotify. Não introduzir extração de streams ou cache paralelo. |
| Persistência | `data/PlaybackStore.kt:39–88` grava JSON em preferências por catálogo. `playback/PlaybackPolicy.kt:7–16` define chaves e valida prefixos. `playback/PlaybackService.kt:2205–2257,2390–2504,2515–2585` salva por evento, a cada 10 s em reprodução e ao encerrar. | A fila local compartilha a chave do catálogo selecionado. Chave ausente pode ler o formato antigo. Valor vazio deve impedir que a fila limpa reapareça. Retomar pausado com a mesma ocorrência e posição. |

## P0 · Integridade, sessão e distribuição

### PR 1 · Retomar a ocorrência correta

**Falha reproduzida.** `PlaybackStore.save` usa `take(200)` quando não há permutação, limita o índice a 199 e conserva os milissegundos da faixa descartada. `PlaybackService.timelineSnapshot` salva o índice atual e `restoreTimeline` reaplica o índice e a posição disponíveis. A comparação só por URI também seria insuficiente em músicas repetidas.

Executei `save` e `load` das classes compiladas de Dev na JVM. Usei um Context de teste e SharedPreferences em memória, 300 itens sintéticos distintos com prefixo `ytmusic:`, duração de 180 s e posição de 43 s. A tabela numera as faixas a partir de 1. O teste isolado cobre serialização e leitura, sem reprodução ou reinício físico.

| Escolha | Ordem salva | Itens lidos | Faixa lida | Posição |
| --- | --- | --- | --- | --- |
| 200 | sem permutação | 200 | 200 | 43 s |
| 201 | sem permutação | 200 | **200** | 43 s |
| 251 | sem permutação | 200 | **200** | 43 s |
| 251 | permutação identidade explícita | 300 | 251 | 43 s |

A leitura pelo catálogo Spotify devolveu vazio no mesmo teste. O caso com permutação identidade verifica o ramo que não recorta a lista. Ainda é necessário testar uma permutação real.

**Proposta.** Extrair uma função pura que mantenha uma janela de até 200 entradas contendo o índice atual e recalcule o índice relativo. Preservar posição, repetição, contexto, ordem e as ocorrências adjacentes quando disponíveis. Manter intacta a permutação existente. Verificar se algum consumidor utiliza o índice como posição absoluta no álbum. Um estado antigo que já perdeu a faixa não permite reconstruí-la com segurança.

**Aceite.** Testar tamanhos 0, 1, 199, 200, 201 e 300, início, limite e fim, URIs duplicadas, shuffle real, fila antiga, fila limpa e troca de catálogo. Em Android, pausar a faixa 251 aos 43 s, salvar, encerrar o processo, abrir e testar a retomada pelo controle do sistema. Conferir faixa, vizinhança e posição com tolerância proposta de 1 s após pausa salva. Sem início espontâneo.

### Próximas PRs P0

Os riscos abaixo foram identificados pela leitura do código. A ocorrência em aparelho real ainda precisa ser demonstrada.

| PR | Evidência e impacto possível | Reprodução e critério de aceite |
| --- | --- | --- |
| 2 · Ciclo do controlador | Em `ui/MainActivity.kt:351–379`, o futuro de `buildAsync` é local. `onStop` libera o controlador que já chegou. Uma conclusão posterior ainda pode instalar o listener e chamar `playPendingSearch`. | Atrasar a conexão, alternar início/parada e girar duas vezes. Concluir os futuros em ordem inversa. Somente a geração ativa recebe comandos, os demais controladores são liberados e a busca toca no máximo uma vez. |
| 3 · Isolamento de Connect | `playback/PlaybackService.kt:1475–1482,1962–1965` limpa Connect e verifica a identidade do motor ao reconectar. `data/RemoteConnect.kt:98–148,241–249` publica vários fluxos. `ui/MainViewModel.kt:1028–1072,1211–1244` inicia operações assíncronas. O filtro em SquareApp protege a tela, mas uma atualização iniciada antes da limpeza pode terminar depois dela. | Atrasar a resposta do Spotify e alternar Spotify → YouTube → Spotify, inclusive com busca e transferência pendentes. Vincular a resposta à geração e à origem. Após cada troca, notificação, fila e botões refletem somente a sessão atual. Um comando remoto antigo não pode pausar o YouTube. |
| 4 · Encerramento e fones | `PlaybackService.kt:1519–1545,1581–1586,2700–2761` guarda um player estacionado em algumas trocas. A destruição libera o player da sessão e condiciona parte da limpeza a `librespot != null`. Verificar a liberação do estacionado, do áudio e dos callbacks. `playback/AudioFocusController.kt:71–107,129–135,211–218` admite retorno de fones em 20 s enquanto mantém foco. | Com Librespot ativo, abrir local, vídeo ou Soloist e encerrar. Registrar criação/liberação por instância. Testar saída Bluetooth, pausa manual, outro fone, chamada e retorno em 5 e 25 s. Não vazar áudio para o alto-falante nem retomar após pausa manual, troca de fonte ou perda definitiva de foco. |
| 5 · Comandos externos e rede | `app/src/main/AndroidManifest.xml:195–202` exporta o serviço de mídia. `PlaybackService.kt:2257,2668` e `MediaBrowseTree.kt:205–225` entregam a sessão e comandos personalizados. `playback/SessionKeeper.kt:72–112` cancela tentativas sem rede e verifica modo manual. | Mapear controles necessários ao sistema, headset e carro. Conferir disponibilidade real de curtir, repetir, rádio e embaralhar por motor e por controlador. Alternar Wi-Fi, modo avião, offline manual e sessão expirada. Nenhum comando indisponível deve fingir sucesso ou reativar o serviço anterior. |

### PR 6 · Verificações automáticas e assinatura

- **CI.** No commit auditado, `git ls-files .github/workflows` não lista arquivos. Os quatro fluxos existentes estão em `android/.github/workflows/`. O `build.yml` desse diretório chama `:app:assembleDev` para todas as ABIs. A execução [50707749479](https://github.com/multiseada2/lume-player/actions/runs/50707749479) publicou o site. Não validou o Android. Adicionar em PR própria um fluxo na raiz com diretório de trabalho `android/`, permissões mínimas, JDK 17, SDK 37, NDK 28.2.13676358, CMake 3.22.1, Rust ARM64, cargo-ndk e Node. Exercitar checkout limpo e cache aquecido. Rodar testes, verificação JS, assemble e lint. Guardar relatórios mesmo em falha. Evitar copiar os fluxos de distribuição do upstream.
- **Assinatura.** `android/app/build.gradle.kts:53–66,91–115,137–154` mantém `com.joao.lume.square`, mínimo 26, alvo 35 e configura fallback para debug em dev e release. O APK publicado usa Android Debug. A outra máquina pode ter uma chave debug diferente. Comparar o certificado com o instalado e impedir distribuição automática em caso de divergência. Separar artefatos de teste de publicação, proteger o material de assinatura fora do Git e testar atualização por cima da 87 com dados existentes. Qualquer mudança de certificado exige uma estratégia de migração validada antes de liberar a atualização.
- **Aceite.** Uma PR com teste propositalmente quebrado falha e arquiva o relatório. Uma compilação sem credenciais de publicação roda os testes sem publicar. Uma assinatura divergente interrompe a etapa de distribuição. A release inclui SHA-256, fonte correspondente e licença.

### PR 7 · Resolver as traduções sem ocultar erros

`android/app/build/reports/lint-results-dev.xml` aponta **58 chaves distintas** de `android/app/src/main/res/values/strings.xml` com `MissingTranslation`. A contagem por idioma inclui mais de uma ocorrência da mesma chave. Há 32 chaves `web_sdk_*`. Outras envolvem normalização, vidro, silêncio, shuffle e retrospectiva. Português não aparece entre os idiomas pendentes, o que não atesta a qualidade da tradução.

| Idioma | hi | tr | de | es | ru | ja | ko | vi | zh | it | fr |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Chaves ausentes | 58 | 58 | 55 | 52 | 52 | 18 | 18 | 18 | 16 | 10 | 4 |

Separar em lotes por recurso, conferir os qualificadores existentes, preservar argumentos, quebras e nomes de marcas, revisar com falantes e testar fontes ampliadas. Aceitar quando o lint retornar zero erros, sem desativar a checagem ou tratar textos visíveis como intraduzíveis. Classificar os 874 avisos e 10 sugestões separadamente. A pendência impede uma verificação limpa de distribuição, sem demonstrar por si só falha de playback.

## P1 · Medir e reduzir a espera do Spotify

**PR 8 — Capturar tempos e tratar falha explícita do player web.** `app/src/main/assets/websdk/player.html:27–36` aceita a tentativa e descarta a rejeição assíncrona de `nextTrack()`. Em um teste isolado com a função real e um SDK simulado retornando uma promessa rejeitada, o resultado imediato foi verdadeiro e a função não emitiu evento de erro. `playback/websdk/WebSdkPlayer.kt:39–55` prevê outra tentativa em 1,6 s se o comando ainda estiver pendente. É um caminho plausível de espera quando não chega outro evento do SDK. Não foi medida uma espera de 1,6 s com conta real.

1. Instrumentar com relógio monotônico o toque, despacho, confirmação da URI, estado pronto e primeiro áudio quando observável. Separar indicador visual, confirmação do serviço e som. Para saídas sem acesso ao áudio, registrar a confirmação e medir o som externamente em ensaio autorizado. Não registrar tokens, títulos ou URIs pessoais.
2. Repassar a rejeição ao Android com identidade da tentativa. Fazer uma única recuperação se a geração, fonte, faixa e intenção de tocar ainda forem atuais. Conservar o limite de tempo para ausência de resposta. Cobrir sucesso tardio, erro tardio, duplicatas, edição da fila, voltar, pausa, troca de conta/fonte e dois avanços rápidos.
3. No Soloist, `playback/QueueProjection.kt:24–31` e `playback/soloist/SoloistPlayer.kt:1020,1273–1308` distinguem envio imediato e agrupamento de 100 ms. Medir comandos emitidos e faixa final antes de alterar o intervalo. Comparar Web, Soloist, Librespot e Connect separadamente, com conta habilitada.
4. Por cenário, registrar pelo menos 30 trocas em condições equivalentes, cache frio e quente, Wi-Fi e rede limitada. Comparar p50, p95, erros, reinícios e divergências de faixa entre 87 e candidata. Aceite proposto para a rejeição explícita — iniciar recuperação sem esperar o temporizador, sem duplicar comandos nem piorar o p95 de sucesso.

**PR 9 — Reduzir custo de salvar e desenhar a fila.** A coleta de `timelineSnapshot` percorre todos os itens antes do recorte. `PlaybackService.kt:48,2390–2424,2473–2504` desloca parte da gravação agendada para IO, mas a coleta ainda ocorre no looper principal. Troca de motor e encerramento também chamam `savePlayback` diretamente. Medir tempo de coleta, serialização, espera do lock, memória e quadros perdidos com 20, 200 e 1.000 itens. Comparar ordem normal e embaralhada. Se confirmado o custo, aproveitar a janela da PR 1 antes de materializar metadados. Manter chamadas do Player no looper correto e preservar ordem de gravação. Aceitar se a fila continuar correta após morte de processo e o p95 do trabalho na thread principal cair nas filas longas.

## P2 · Lume Glass 2.0 e acessibilidade

**PR 10 — Orçamento de quadros e controles acessíveis.** A versão 87 usa uma camada a menos para capa estática no perfil leve em `ui/player/PlayerScreen.kt:1200–1208,1418–1420,1539`. A comparação anterior de Capa ↔ Efeitos no emulador por software encontrou medianas de 69–81 ms na 87 e 150 ms na 86. Esses dados não medem telefone nem Spotify.

- Medir 87 e candidata em celular básico a 60 Hz e dispositivo capaz de 120 Hz. Confirmar a frequência efetiva. Repetir abertura e fechamento do player, rolagem, gestos, efeitos, letras, Spectrum, capa estática e animada. Coletar FrameTimeline/Perfetto ou gfxinfo, p50/p95, quadros fora do prazo, memória e temperatura. Usar 16,7 e 8,3 ms como referências por quadro a 60 e 120 Hz.
- Testar economia de energia, animações desativadas, TalkBack, fonte a 200%, janela estreita, contraste com capa clara e escura e alvos de toque de 48 dp. Garantir ação e descrição corretas, ordem de foco e restauração da aba, rolagem e fila ao voltar das configurações. Só ampliar o vidro se o perfil leve mantiver ou reduzir quadros atrasados sem perder comandos.

## P3 · Valor para a biblioteca e as letras

**PR 11 — Letras.** Separar busca externa e letra sincronizada disponível por faixa. Usar conteúdo autorizado, descartar retorno atrasado após avanço e oferecer estado acessível de ausência. Testar faixa sem letra, sincronização após seek, rede perdida e duas trocas rápidas. Aceite — nenhum verso da faixa anterior e busca externa identificada.

**PR 12 — Biblioteca offline.** Validar a necessidade com usuários antes de criar controles. Priorizar reencontro de arquivos locais após mudança de permissão, remoção e reindexação. Com rede desligada, restaurar a seleção sem duplicar itens ou iniciar áudio sozinho. Preservar IDs, banco, favoritos e histórico por origem.

## Verificações e limites da auditoria

| Executado no projeto Android | Resultado |
| --- | --- |
| `gradlew.bat --no-configuration-cache --max-workers=4 :app:testDevUnitTest --rerun :app:assembleDev :app:lintDev --continue` | 113 testes em 24 suítes, zero falhas, erros ou ignorados. APK dev ARM64 compilado em execução separada e atualizado na execução conjunta. O comando conjunto terminou com erro apenas no lint. |
| `node tools/test-websdk-next.cjs` | Passou. Cobre a decisão de despachar com SDK simulado. Os testes adicionais de persistência e rejeição foram executados na JVM e no Node fora da suíte. Incorporá-los às PRs 1 e 8. |
| `apksigner verify --print-certs` | Certificado SHA-256 do APK reconstruído igual ao do publicado, `ae0eea1ec384d829aa7b16334e2bf90dd585df77cc6793ed108ae721ccbedecb`. O APK baixado na publicação correspondeu ao hash das [notas](../../docs/lume/RELEASE.md). |
| Preparação da máquina | O primeiro build encontrou falha de configuração do Git no clone de Bungee, cache Cargo incompleto e ausência de dlltool no PATH. A compilação passou com cache local Bungee v2.4.24 e Eigen, cache Cargo reextraído e ferramenta do compilador no PATH. Não foi demonstrado build em executor limpo. |

A suíte em `app/src/test` cobre, entre outros, `PlaybackPolicyTest`, `PlayQueueTest`, `PlaybackSyncTest`, `QueueProjectionTest`, `ConnectDevicesTest` e `PanelMaterialTest`. Não há testes versionados em `app/src/androidTest` nesta revisão. O teste anterior da 87 em emulador cobriu instalação sobre a 86, retomada pausada e dois avanços no YouTube Music. Não o repeti na auditoria.

**Pendências externas.** Requerem conta Spotify habilitada e segundo dispositivo os fluxos reais de Connect, autorização, token expirado e recuperação do SDK. Requerem hardware os testes de som, Bluetooth, interrupção por chamada, áudio em segundo plano, telas de 60/120 Hz e consumo. Ainda faltam testes instrumentados de encerramento, rotação, retorno das configurações, fila longa e troca de serviço com respostas atrasadas. Nenhuma dessas validações deve ser inferida dos testes unitários.
