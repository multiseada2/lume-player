# Sessão YouTube no Desktop

Referência consultada: Aeri v0.5.1, `src/login.rs`, `Site::start`, `WebContext` e gerenciamento de perfil. O Aeri usa também um processo auxiliar e transferência de sessão para seu backend; isso não foi incorporado ao Lume nesta alteração.

O Lume reutiliza uma única instância WebView2 para navegação e um diretório de perfil persistente entre aberturas. Navegar não recria o player; sair da aba oculta a janela. Home, pesquisa, biblioteca YouTube Music e entrada/saída Google usam o mesmo contexto. Credenciais e cookies permanecem no WebView2. A biblioteca nativa oferece as playlists locais e o catálogo público; a biblioteca autenticada abre no site oficial.

Removidos: módulo de conta Google por API, callback local, importação de configuração, configuração Google no build/workflow e botões associados. A autenticação Spotify foi preservada. Dados antigos não são apagados automaticamente durante a migração.

Validação local: testes e compilação Linux registrados em `/workspace/scratch/lume6/no-google-oauth-tests.log`. A parte WebView2 é exclusiva de Windows e ainda requer validação de login, troca de conta, reinício, saída, reprodução e manutenção da sessão. O Google pode recusar login incorporado; não há promessa de equivalência funcional completa ao Android nem de ausência de anúncios.

Clippy (`--workspace --all-targets --locked`) passou nesta revisão, com avisos existentes. `git diff --check` passou. Os testes de integração Windows/WebView2 continuam pendentes.
