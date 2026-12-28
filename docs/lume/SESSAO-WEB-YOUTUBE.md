# Sessão YouTube do Lume — integração com a biblioteca

O login ocorre na página Google dentro do WebView2 do próprio Lume, seguindo o fluxo de janela web do Aeri v0.5.1. O player reutiliza seu perfil `youtube-webview`. A sessão criada nesse perfil passa a alimentar as chamadas autenticadas do catálogo YouTube Music, o perfil e a biblioteca nativa. Não há cliente Google configurado pelo usuário nem importação de JSON.

O Lume consulta somente cookies pertencentes a YouTube no seu WebView, depois que a navegação retorna ao YouTube. Senhas não são lidas. A cópia usada pelo backend fica no armazenamento privado existente (DPAPI no Windows). A sessão só é enviada ao host fixo do catálogo, nunca para imagens, Discord ou endereços de vídeo. Não há leitura do perfil do navegador pessoal nem logs de valores de sessão.

Trocas de sessão incrementam uma geração: respostas anteriores são descartadas, perfil e biblioteca são invalidados e recarregados. A biblioteca autenticada tem limites de páginas, itens e profundidade de parsing. Sair limpa a cópia local e solicita a limpeza dos dados do WebView. Playlists locais e a fila Spotify permanecem independentes.

O botão de perfil no topo da barra lateral usa a foto do serviço selecionado. A troca de serviço garante uma carga de perfil; a foto ocupa o círculo sem o cristal sobreposto. Enquanto a imagem carrega, falha ou não existe, aparece o cristal Lume.

A área de vídeo mantém a marca Lume e recebeu controles de reproduzir/pausar, avançar/voltar dez segundos e velocidade. O código do FreeTube v0.26.1-beta foi consultado como referência arquitetural, sem copiar seus componentes AGPL para o aplicativo. Seu motor Shaka/youtubei.js é diferente do WebView atual e não foi incorporado. O player atual continua sendo o site oficial e pode mostrar anúncios. Não há uBlock integrado nem alegação de reprodução sem anúncios.

## Evidências e limites

Os testes usam apenas dados sintéticos: cookies sem credenciais reais, formatos de autorização, rejeição de caracteres de cabeçalho, tamanho máximo e parsing/deduplicação de playlists. As respostas tardias continuam cobertas pelos testes existentes de geração e identidade. Logs locais em `/workspace/scratch/lume6/`.

Login real Google, playlists particulares, conta sem canal, troca de marca/canal, renovação e logout precisam de validação autorizada no Windows. O Google pode recusar login incorporado. Não há alegação de equivalência completa com Android ou Aeri antes desses testes. Não foram buscados ou reproduzidos vídeos/músicas protegidos durante a implementação.

## Teste no Windows • Lume 6.0.0-pc.1

1. Extraia o ZIP do instalador e abra o arquivo terminado em `-Setup.exe`. O instalador reutiliza a tela de boas-vindas do Lume, permite escolher a pasta e oferece atalho na área de trabalho. Uma instalação existente pode ser substituída. Para testar sem reinstalar, use o pacote portátil.
2. No Lume, escolha **YouTube → Biblioteca → Entrar com o Google**. Confirme a conta no Google. Após a validação do perfil, o Lume volta à Biblioteca. Confira o nome, a foto e uma playlist privada do canal ativo.
3. Salve uma playlist no YouTube Music e use **Sincronizar playlists** no Lume. A lista também é consultada a cada cinco minutos de uso ativo do YouTube. A sincronização traz dados para o Lume. As playlists locais continuam no PC. Uma playlist já aberta pode precisar ser recarregada.
4. Troque de canal no YouTube, confira a nova biblioteca e reinicie o programa para verificar a persistência. Em **Configurações → Conta do YouTube Music**, saia e confira se o perfil e as listas da conta desapareceram.

O WebView2 fornece o índice da conta e o identificador do canal delegado quando disponíveis. Uma renovação de cookies da mesma identidade preserva as páginas abertas. A biblioteca tenta a ordenação por atividade recente e usa a página padrão se o formato mudar. A leitura é limitada a 100 páginas, 2.000 listas e 5.000 faixas por playlist comum. Uma falha em uma página posterior pode deixar a lista parcial. A sincronização manual permite tentar de novo.
