# Rich Presence do Lume — investigação

## Evidências confirmadas

1. `sync_discord` usava apenas o estado do motor de áudio. Vídeos abertos no WebView não alimentavam esse estado. Consequência: ausência do vídeo atual ou exibição da faixa pausada anterior. Correção: coleta limitada de metadados públicos do player web (ID, título, canal, posição, duração, pausa), com validação e descarte de respostas de uma URL anterior. Nenhum cookie/avatar é incluído no payload Discord.
2. A integração exige um Application ID registrado como Lume. Sem ID configurado, `discord::spawn` retorna `None`. Uma DLL não substitui esse cadastro. A consulta às variáveis Actions do repositório retornou HTTP 403, portanto não foi possível confirmar a configuração externa. O workflow agora informa se o ID foi fornecido ao build sem imprimir seu valor. O campo em Configurações permite configuração local.
3. O nome do aplicativo exibido pelo Discord pertence ao cadastro da aplicação. Não pode ser corrigido apenas alterando o texto do payload ou reutilizando o ID de outro projeto. O ID upstream permanece rejeitado.

## Transporte e conteúdo

Preservado IPC oficial por named pipe no Windows, sem DLL adicional. A atividade usa Listening, nome do serviço, título, artista/canal, miniatura/capa pública e timestamps da posição real. Pausa remove timestamps; parada, privacidade e desativação limpam a atividade. Alterações de capa e metadados também atualizam a presença.

O emissor confirma a resposta com nonce e responde a pings. Conexão pronta e atividade aceita/rejeitada têm diagnósticos diferentes. As tentativas retiram recursos opcionais gradualmente, preservando a capa até os últimos formatos. Há limite de cinco formatos por atualização e reconexão progressiva. Aceite do protocolo não comprova que outro usuário vê o cartão.

Teste adicional com par de sockets local: servidor simulado lê os frames, envia ping e duas rejeições e só então confirma o terceiro formato; verifica serviço, título e manutenção da capa. O cliente responde corretamente ao ping e para no aceite. Testes não abrem conexão com Discord real.

## Ainda pendente

Configuração de ícone/arte no Developer Portal; Discord Desktop aberto no Windows; atividade habilitada nas configurações de privacidade do Discord; teste com cada serviço, reinício do Discord, vídeo minimizado e visualização por outro usuário. Perfis e aplicativos com níveis de privilégio diferentes no Windows também precisam de verificação no computador afetado. Não há diagnóstico suficiente para afirmar que uma dessas hipóteses é a causa naquele PC.

O teste real existente `live_discord_application` continua ignorado por exigir uma sessão Discord e configuração autorizadas. As verificações locais ficam em `/workspace/scratch/lume6/discord-deep-tests.log` e `web-video-presence-tests.log`.

## Application ID recebido

O proprietário forneceu `1587191792527482924` nesta conversa. O endpoint público do Discord confirmou o nome `lume` e ausência de ícone cadastrado. Esse ID passa a ser o padrão embutido no Lume; configurações explícitas continuam disponíveis. A chave pública não é usada pelo IPC e não foi incorporada. A falta de acesso às variáveis Actions deixa de impedir a configuração do executável. Continua pendente conferir o cartão no Discord Desktop real.
