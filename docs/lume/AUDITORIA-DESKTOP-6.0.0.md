> Revisão posterior: o fluxo Google anterior foi removido a pedido do usuário. Relatos abaixo sobre tokens, cliente de build, importação e testes desse fluxo são históricos e não descrevem o código atual. A conta YouTube agora é acessada no perfil persistente WebView2; a biblioteca autenticada fica no site oficial, sem sincronização ao catálogo nativo. O login Windows ainda não foi validado.

# Auditoria do Lume Desktop 6.0.0 — candidata local

Base: `c62d39a`, branch `adl-discord-liquid-glass`, referência Desktop `v5.0.5-pc.4`. Pacote proposto: `v6.0.0-pc.1`. Não houve push, tag remota, publicação ou mudança no Android.

**Resultado:** melhorias implementadas e testes locais executados; não há aceite para lançamento Windows. A configuração oficial do Google, o aplicativo Discord e a validação gráfica continuam pendentes. Esta revisão não certifica o Desktop inteiro.

## Problemas confirmados e correções

Os caminhos da tabela são relativos a `desktop/crates/`.

| Severidade | Arquivo / símbolo | Condição e impacto | Correção e evidência |
| --- | --- | --- | --- |
| P1 | `rustify-core/src/ytm/account.rs::sign_out` | Falha na revogação remota impedia remover a sessão local; o usuário podia permanecer conectado sem rede. | Remoção local antes da revogação, que passa a ser uma tarefa independente e limitada pelo timeout HTTP. Revisão de código; revogação Google real pendente. Falha de remoção do arquivo ainda é reportada. |
| P1 | `account.rs::sign_in`, `worker.rs::Event`, `session.rs::accept_page_reply` | Uma resposta de conta/perfil antiga podia ser aplicada depois de uma troca ou cancelamento. | Geração de conta, commit serializado com cancelamento, identificação do serviço e requisição de página. Teste `late_profile_a_never_replaces_b_or_another_service`; testes do namespace do avatar. Fluxo OAuth completo ainda precisa de teste com provedor simulado/contas autorizadas. |
| P1 | `rustify/src/worker.rs::image`, `rustify-core/src/client.rs::get_public_image` | Imagem remota era recebida e decodificada sem orçamento específico de imagem. | Download com limite de 8 MiB, timeout existente de 14 s, dimensões máximas de 8192 × 8192 e limite de alocação de 64 MiB na decodificação, fora da thread gráfica. Cache preexistente também tem limite de entrada. |
| P2 | `worker.rs::fetch_for`, `shell.rs::me` | YouTube exibia perfil genérico; o cristal cobria parte de uma foto válida. | ID, nome e miniaturas do canal persistidos; recuperação de sessões antigas em segundo plano; avatar sem sobreposição; tooltip identifica nome e serviço. Testes de migração e seleção de hosts. Captura real pendente. |
| P2 | `session.rs::sync_discord` | A deduplicação ignorava mudanças tardias de capa e metadados. | Metadados e fontes da capa passam a compor a chave de atualização. URI, posição e duração continuam participando. |
| P2 | `rustify-core/src/discord.rs::try_candidates` | Primeira rejeição removia toda a arte. | Cinco formatos limitados: completo; sem links/botões; sem ícone pequeno; arte Lume; texto. Para no primeiro aceite. Transporte simulado cobre todas as etapas e falhas. |
| P2 | `discord.rs::run_loop` e transporte Unix | Conexão era confundida com aceite; sondagem Unix consumia um byte do protocolo. | Estados separados, confirmação por nonce, sondagem sem consumir bytes, tratamento de ping, agregação de eventos, intervalo de 5 s para alterações e reconexão progressiva de 1–30 s. Cartão real Windows pendente. |
| P2 | `shell.rs`, novo `ambient.rs` | Fundo dependia da posição da faixa e usava apenas uma forma; seek alterava o movimento. | Relógio visual acumulado, seis cenas distintas, até 192 primitivas; testes de limites e sorteio sem repetição. O teste lab atualizado verifica que seek não avança o relógio, mas sua execução gráfica está bloqueada. |
| P2 | `rustify-core/src/local_files.rs`, testes | Clippy atual rejeitava duas permissões Unix escritas como decimal zero. | Literais `0o000`, sem alteração de comportamento. |

Nenhum P0 foi confirmado nesta revisão. Isso não equivale à inexistência de P0 em áreas não validadas.

## Cobertura por área

| Área | Estado | Evidência e limites |
| --- | --- | --- |
| Conta e privacidade | Parcial | Fluxo desktop mantém navegador externo, PKCE, state, loopback, prazo de 180 s e escopo de leitura. Callback rejeita parâmetros duplicados. Tokens continuam no armazenamento privado do projeto, com DPAPI no Windows. Logout local e troca corrigidos. Instalação limpa com Google, renovação/revogação reais e troca A/B completas não executadas. |
| Perfil e dados externos | Parcial | Cache do avatar separado por serviço/identidade, respostas de página filtradas por geração; imagem antiga não muda a referência atual. Limites de rede/decodificação adicionados. Validação de importação existente e limites de playlists revisados. Falhas adversas de rede/imagem e inspeção visual ainda precisam de laboratório gráfico. |
| Player | Parcial | Suíte existente de áudio/player/filas executada; esta entrega não altera direitos de reprodução nem reconstrói autenticação de terceiros. Pausa/seek de presença revisados. Saída de áudio, suspensão e retomada no Windows e reprodução autenticada real não executadas. |
| Estado e concorrência | Parcial | Testes de preferências, snapshot, cache, retorno atrasado e gravação temporária interrompida. Fila Spotify não é apagada pelo login YouTube. Sem teste de queda de energia real, estresse prolongado ou comprovação de durabilidade física em disco. |
| Interface e acessibilidade | Parcial | PT-BR e demais catálogos atualizados; dois temas usam o mesmo renderizador. Preferência do Windows para animação da área cliente incorporada, além de reduzir movimento e modo simples/economia. Lab preparado para 100%, 125%, 150% e 200%; falhou por ausência de adaptador gráfico. Contraste, teclado, janela mínima e recortes não recebem aceite visual. |
| Distribuição | Parcial | Versão padrão `6.0.0-pc.1`; fluxo de PC valida cliente Google antes do build; teste seleciona 6.0.0 sobre 5.0.5 e rejeita downgrade/pacote sem checksum. Testes existentes de restauração da atualização executados. Build Windows, assinatura, instalação limpa e entrega pelo atualizador real pendentes. |

## Discord e dependências externas

O IPC existente oferece handshake, envio, confirmação e imagens; não foi identificada necessidade técnica de acrescentar uma DLL para estas correções. Nenhuma DLL foi baixada ou injetada. Os testes simulados validam o protocolo, não a apresentação visual do Discord.

O mantenedor ainda precisa registrar uma aplicação chamada **Lume** e fornecer seu Application ID. Configurar `LUME_DISCORD_CLIENT_ID` não muda o nome de uma aplicação alheia. A interface tem “Testar conexão” e “Escuta privada”. O avatar pessoal nunca é usado pelo construtor de atividade. As capas públicas e ícones precisam ser conferidos no cliente real; aceitação do RPC não garante visibilidade para outras pessoas.

Para Google, o cliente precisa ser do tipo **Aplicativo para computador**, com YouTube Data API v3 e consentimento apropriado para os usuários externos pretendidos. Credenciais de usuário não devem ser usadas no build. Sem configuração, o produto exibe “Login do Google indisponível nesta versão”. O modo visitante continua disponível. A API autoriza os dados que entrega; isso não implica acesso integral a todas as funções do YouTube Music.

O Android `v5.0.0` foi consultado em `ui/SquareApp.kt`, `backend/youtube/YouTubeLoginScreen.kt` e `YouTubeAccount.kt`. Seu fluxo usa WebView/cookies. Nesta candidata, conforme o escopo 6.0.0, foram preservadas a simplicidade, a saída e a troca de conta no PC com navegador externo, sem importar cookies do Android ou do navegador.

## Desempenho e pendências de aceite

As cenas usam dados existentes de espectro, com suavização do motor; não há captura de microfone ou áudio do sistema. A decoração solicita quadros a cada 33 ms; controles mantêm sua própria atualização. O runtime existente evita desenhar janelas ocultas/minimizadas. A opção de espectro informa que reprodução remota usa movimento ambiente.

Não foram medidos CPU, GPU, memória, p95 ou falhas de áudio comparáveis antes/depois. O ambiente não possui adaptador gráfico utilizável. Não há alegação de ganho de desempenho. Ainda faltam medição em Windows, inspeção visual de todas as cenas e a confirmação de que limites de qualidade atendem ao hardware mínimo. A paleta continua derivada da cor da capa com tons próximos; uma extração multicolorida dominante e sua validação visual ficam pendentes.

Prioridade para a próxima validação: cliente Google oficial em perfil limpo; transporte e cartão Discord Windows; build portátil oficial; execução das capturas lab e testes completos de login; acessibilidade/contraste; medições estático, Vinil e janela minimizada. Não distribuir como versão validada antes desses aceites.
