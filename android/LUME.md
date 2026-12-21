# Lume para Android · 5.0.0

Adaptado em dezembro de 2026 a partir do Square 2.13.1 de Lelonio, commit 1c58579b0879006b020d82d74a65dea98718920e. O README original descreve o upstream. A edição Lume conserva as licenças e atribuições do projeto e de seus componentes. Consulte LICENSE e README.md.

Este projeto experimental usa o pacote com.joao.lume.square para testar sem substituir o Lume instalado. Os dados das duas instalações ficam separados. A edição não consulta o instalador de atualizações do Square. O APK oficial do projeto utiliza a mesma assinatura Android Debug da revisão anterior.

## Revisão 88

Em filas sem permutação, a janela persistida de até 200 músicas acompanha a faixa atual. No player web, a rejeição assíncrona do avanço volta ao Android com o identificador do pedido. Respostas antigas não iniciam uma nova reprodução. O controle do Spotify Connect é desativado ao mudar para o YouTube Music.

A ação de CI na raiz verifica o projeto em android/. Builds do CI não são destinados à distribuição. Antes de publicar, execute `./tools/check-distribution.ps1 -Apk caminho-do-apk` no PowerShell com ANDROID_HOME configurado. A chave Debug existente é necessária para atualizar instalações anteriores. Guarde-a fora do Git. O verificador exige o certificado conhecido da revisão 87. Não altere a assinatura sem testar uma migração.

Em dispositivos compatíveis, capture um trace do sistema com as marcações do aplicativo. Procure por `Lume/next/input`, `Lume/web/dispatch`, `Lume/web/sendQueue`, `Lume/web/confirmed`, `Lume/soloist/dispatch` e `Lume/soloist/began`. Os eventos não incluem dados pessoais. A confirmação do motor não mede a chegada do som ao alto-falante. Veja o [plano e critérios de validação](docs/LUME5_PLAN.md).

## Revisão 87

A revisão 87 mantém a assinatura da revisão 86. No perfil Desempenho, a capa estática e os painéis usam uma transição de conteúdo sem uma segunda camada de opacidade. A película de fundo leva 200 ms. O player evita reposicionar o painel a cada quadro de abertura.

No Spotify, o Soloist mantém o primeiro comando imediato e agrupa os avanços seguintes em 100 ms. O player web tenta avançar pela fila do SDK quando a faixa atual e a próxima coincidem, a fila não sofreu edições e o player está pronto. Duplicatas consecutivas ou uma divergência usam o envio da fila. Sem confirmação em 1,6 s, o player tenta o envio da fila se a solicitação continuar ativa. O Lume reutiliza os metadados da fila e deixa o buffer de áudio do Spotify com o próprio motor.

Os testes de decisão estão em QueueProjectionTest e em `node tools/test-websdk-next.cjs`. O segundo usa um SDK simulado e verifica apenas o envio do comando. Faltam testes com conta Spotify e medição do tempo até o áudio em aparelhos reais.

A revisão 86 atualiza as revisões 83 a 85 com a mesma assinatura de teste. O perfil Desempenho mantém a película e os reflexos, sem desfoque de tela inteira ao abrir painéis. Equilibrado e Qualidade reutilizam os efeitos em até seis e dezesseis níveis. A animação e o escurecimento acompanham o progresso contínuo do gesto. A economia de bateria libera a preferência da janela pela maior frequência até 120 Hz.

Para comparar versões, abra a mesma faixa, pause no mesmo ponto e alterne quatro vezes entre Efeitos e Capa. Registre a distribuição com adb shell dumpsys gfxinfo com.joao.lume.square depois de zerar os contadores. Repita com o mesmo perfil. O emulador com renderização por software apresenta atrasos e não valida a taxa de quadros em aparelhos reais.

## Alterações

- Identidade Lume na abertura, ícone, título, notificações e controles. Tema inicial escuro, âmbar e cores extraídas da capa.
- Spectrum com 24 bandas a partir do PCM nos caminhos de áudio do próprio player. A análise para quando o player fecha ou o app sai de primeiro plano.
- Modo automático de capas que prefere Canvas no Spotify e permite usar a capa animada do Apple Music se o catálogo tiver uma correspondência. A seleção manual continua em Configurações. Pode aparecer apenas a imagem estática.
- Busca no Letras pelo navegador a partir das opções de letra. As fontes internas existentes dependem do serviço e da faixa.
- Perfil de desempenho inicial para dispositivos de pouca memória ou com heap de até 192 MB. Resolução de captura reduzida durante a transição na camada adaptativa. O Android escolhe a taxa efetiva.
- Correção do fechamento após falha de abertura na fonte de áudio e testes de recuperação.

## Revisão 86

O player mantém uma fila por serviço e só permite controle por Spotify Connect no catálogo Spotify. Ao mudar de catálogo, o serviço pausa o player anterior, cancela tarefas dele e troca o motor de reprodução. A fila antiga continua disponível para o serviço correspondente. O nome do serviço aparece no topo do player para faixas iniciadas pela busca e o painel usa a cor da capa.

O Media3 pode antecipar a próxima faixa em memória sem abrir um segundo player para o cache. Os alvos são dois segundos para arquivos locais, quatro segundos para YouTube Music e um segundo e meio para redes tarifadas ou aparelhos de pouca memória. A economia de bateria ou a restrição de dados em segundo plano desativa a antecipação de rede quando o perfil é calculado na criação do player ou na mudança de faixa. O Spotify conserva o buffer do motor selecionado. A duração realmente carregada depende do formato, do buffer da faixa atual, da fonte e da rede.

Compilação dev ARM64 verificada com 109 testes unitários em 17 de dezembro de 2026. No emulador API 37, o fluxo YouTube Music → Spotify sem login → YouTube Music restaurou a fila pausada e permitiu retomar a reprodução. O fluxo com duas contas autenticadas, o áudio físico e a taxa de atualização em hardware real ainda precisam de validação.

## Revisão 85

Controles de reprodução com centro claro tingido pela capa, título em destaque e mini player de alto contraste. Na troca de painel, o tamanho do palco muda uma vez e o conteúdo faz a transição. No modo leve o player dispensa a gravação das camadas de fundo que o vidro não utiliza.

## Build

Veja docs/DEVELOPMENT.md e app/build.gradle.kts. O build local usou JDK 17, SDK 37, NDK 28.2.13676358, CMake 3.22.1, Rust para aarch64-linux-android e cargo-ndk. Execute gradlew.bat :app:assembleDev :app:testDevUnitTest. A saída dev é de teste para arm64-v8a. A verificação :app:lintDev passou na revisão 88 com avisos. O uso de motores não oficiais pode sofrer interrupções ou restrições de conta.
