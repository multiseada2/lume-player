# Lume Desktop • Privacidade na versão de teste para Windows

O Lume é um cliente independente. Spotify, Google, YouTube e Discord têm políticas próprias. Use contas e conteúdo que você tem autorização para acessar. A disponibilidade dos recursos depende dos serviços.

## O que fica no computador

O aplicativo usa a pasta local do usuário para guardar preferências, histórico, referências a arquivos de áudio, favoritos, playlists e cache. A sessão salva do YouTube usa a proteção de dados do Windows (DPAPI). O WebView2 mantém um perfil próprio com cookies e dados de sites. As preferências e o histórico local não têm a mesma proteção da sessão. Evite compartilhar seu perfil do Windows e nunca envie a pasta de dados, cookies ou códigos de login em um relatório de erro.

## Conexões e escolhas

- Ao pesquisar ou reproduzir conteúdo, o serviço recebe os pedidos, o endereço IP e, se conectado, dados da sessão. A janela Vídeos usa a mesma sessão do login Google. Digite credenciais apenas na página do Google. O filtro opcional de anúncios atua localmente na janela de vídeo, pode interferir na reprodução e não garante a remoção de anúncios. Verifique os termos do serviço.
- Ao ativar o compartilhamento no Discord, o cliente pode mostrar título, artista, capa, link e tempo da faixa aos seus contatos conforme suas configurações. Em Configurações, use a escuta privada ou desative o compartilhamento. Confira a escolha após atualizar uma instalação anterior.
- Consultas de atualização acessam o GitHub. Capas e letras podem envolver serviços externos. Esses fornecedores podem tratar dados fora do Brasil.

## Como controlar seus dados

Em Configurações, desative ou limpe o histórico local de reprodução do YouTube. Isso não exclui dados do histórico da conta Google. Para desvincular a conta, escolha Sair. O Lume solicita a limpeza dos dados de navegação do perfil integrado e remove a sessão salva. Histórico local, favoritos e arquivos exportados podem permanecer após sair ou desinstalar. Em um PC compartilhado, use perfis separados. Para revisar acessos e dados nos serviços, abra as configurações de privacidade da conta correspondente.

Este resumo técnico descreve a versão de teste. Os termos dos fornecedores e os controles do Windows também se aplicam.
