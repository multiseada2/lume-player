# Revisão do Lume Desktop 6

As alterações ficam em desktop/. A tag v5.0.0 foi consultada como referência Android, sem editar seus arquivos. O ZIP Android anexado excedeu o limite de transferência de 32 MiB e não foi comparado byte a byte. A base PC usada foi o checkout que contém a91ef6196cea6fa587e7670d92529d790feb02be e os registros posteriores de teste.

## Conta Google

O código anterior só reagia a uma mudança da sessão. Se o Google retornasse a sessão já persistida, o perfil não era consultado novamente e youtube_login_pending ficava ativo. Uma falha de perfil também não encerrava essa espera. A revisão valida novamente o perfil ao retornar uma sessão existente, encerra a espera quando o perfil falha e limita a tentativa a dois minutos. A página de autenticação tem Cancelar e Tentar novamente. Uma nova tentativa força a navegação para a página Google.

As configurações da conta apresentam Entrar quando desconectado e Sair quando conectado. Playlists continuam na Biblioteca, com sincronização manual. No primeiro início sem sessão, as configurações oferecem conectar Spotify, conectar YouTube ou pular. Atualizações com sessão existente não repetem a oferta. O login continua sendo uma página oficial Google separada da biblioteca dentro do WebView2 do Lume. Não há formulário próprio de senha. A conta permanece no perfil WebView exclusivo do aplicativo.

A análise do código explica a espera ilimitada. Não houve reprodução de um login real nesta máquina. O Google pode recusar autenticação em navegador incorporado. O tratamento de erro não garante que o provedor aceitará esse fluxo. Conta sem canal, múltiplas contas e revogação remota precisam de validação no Windows. Nenhuma credencial deve ser enviada por chat.

## Persistência e atualização

O diretório legado de dados foi preservado. As gravações de preferências e sessões agora sincronizam o arquivo temporário antes da substituição. A proteção DPAPI permanece no Windows. As opções de efeitos e presets personalizados são persistidas em Extras. Os testes de configurações usam arquivos temporários.

A programação automática das atualizações passou a usar Instant, compartilhado entre a janela visível e o processamento minimizado. Assim a consulta também pode começar com o aplicativo minimizado. Mantidos intervalo de seis horas, atraso de dois segundos da consulta automática, seleção exclusiva de assets desktop e SHA256 antes da instalação. O resultado fica aguardando a interface ser restaurada. O usuário continua decidindo quando atualizar. Erros não iniciam instalação automática.

Não foi executada uma atualização sobre um perfil real. A reinstalação e o instalador precisam de teste prático no Windows. Não houve publicação de release.

## Fundos

A seleção oferece Estático, Espectro ao vivo, Onda, Aurora e Prisma. As demais opções antigas migram para Espectro ao vivo. O espectro vem do tap de áudio local já existente, com graves, médios, agudos, suavização e detecção de subida de energia nos graves. Ele controla intensidade, deslocamento e largura dos elementos. O silêncio deixa de fazer avançar o movimento. Pausa usa o fundo estático. Reprodução via WebView ou remota usa fundo estático e a limitação aparece nas configurações. Reduzir movimento e economia de energia continuam respeitados.

As miniaturas das configurações são prévias ilustrativas e não capturam áudio. Testes de geometria limitam a quantidade de elementos. Não houve inspeção visual dos dois temas nesta revisão nem medição real de CPU/GPU.

## Efeitos locais

A referência Android confirmou Original (1/1/0), Slowed + Reverb (0,85/0,92/0,55) e Sped Up (1,25/1,25/0). O PC usa SoundTouch para tempo e pitch independentes e uma rede de atrasos para reverb com transição gradual. O algoritmo de reverb difere do efeito EnvironmentalReverb do Android.

Os controles ficam nas configurações e usam os componentes visuais existentes. É possível salvar e excluir até 32 presets pessoais. Velocidade e pitch variam entre 0,5 e 2. A rede de áudio é aplicada à saída local compartilhada por Spotify e YouTube. Vídeos WebView e dispositivos remotos mantêm seu som original e essa limitação está descrita no produto.

Pausar, retomar e buscar posição limpam a saída pendente do processador. No fim da faixa, o pipeline esvazia o SoundTouch antes de permitir o avanço da fila. Um teste sintético cobre essa drenagem. O efeito introduz latência de processamento. O progresso de origem pode antecipar o som por esse pequeno buffer. Os testes usam senoides sintéticas para verificar pitch e consumo acelerado da origem, além da transparência em Original. Ainda faltam audição prática, transições entre faixas, final de faixa, desempenho do callback em hardware mais lento e avaliação subjetiva da qualidade. A biblioteca SoundTouch pode reservar memória internamente durante o processamento. Não se afirma ausência de alocações no callback.

As licenças e instruções para reconstrução com os fontes SoundTouch estão em desktop/licenses/. Não foram obtidas ou reproduzidas músicas durante esta revisão.

## Assinatura

O empacotador cria um launcher e incorpora o portátil completo antes da assinatura do instalador. O extrator reconhece o footer antes da tabela de certificados Authenticode. Assim a assinatura do portátil não é destruída ao instalar. O parser mantém compatibilidade com o instalador Lume anterior. Um teste sintético verifica o offset, o payload e a exclusão do certificado do launcher.

O script sign-windows.ps1 aceita um certificado existente no armazenamento CurrentUser/My, verifica validade, uso de assinatura de código, assinatura resultante e timestamp. Sem LUME_SIGNING_THUMBPRINT, os arquivos permanecem sem assinatura. Nenhum certificado foi fornecido. O editor exibido será o titular validado no certificado. Consulte desktop/CODE_SIGNING.md para a configuração externa. A antiga afirmação sobre aprovação SignPath do Rustify foi removida da documentação do Lume.

A assinatura real, sua validação pelo Windows e reputação SmartScreen permanecem pendentes de certificado e teste. O workflow público de release não foi acionado.

## Verificação

As evidências locais ficam em /workspace/scratch/lume-pc-review/. Os testes usam PKG_CONFIG_PATH=/workspace/scratch/lume-native/lib/pkgconfig, BINDGEN_EXTRA_CLANG_ARGS=-I/usr/lib/gcc/x86_64-linux-gnu/14/include e os perfis de teste sem símbolos de depuração. Executados cargo check --workspace --locked e cargo test --workspace --locked na pasta desktop. Os resultados finais e a compilação Windows são registrados após a conclusão dos comandos.

A verificação final local terminou com 481 testes aprovados, nenhuma falha e 24 ignorados. cargo check --workspace --locked passou. A formatação dos módulos novos effects.rs e installer_payload.rs e do módulo ambient.rs passou em rustfmt --check. Permanecem avisos anteriores do compilador e não foi aplicado cargo fmt a todo o repositório para evitar mudanças alheias à tarefa. git diff --check passou e git diff --name-only -- android não retornou arquivos.

O primeiro build Windows encontrou incompatibilidade entre o Clang disponível no windows-latest e a versão dos headers MSVC instalada pelo runner. Os workflows Windows foram fixados em windows-2022 para usar Visual Studio 2022, sem desabilitar a validação de compatibilidade do compilador. O log da tentativa está em windows-failure.log.
