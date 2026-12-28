> Estado atual: o fluxo Google anterior foi removido. A sessão criada no WebView do Lume agora alimenta o perfil e a biblioteca nativa, conforme `SESSAO-WEB-YOUTUBE.md`. O Application ID Lume foi fornecido e configurado; consulte `DISCORD-DIAGNOSTICO.md`. Os relatos anteriores abaixo são históricos; serviços reais e cartão Discord ainda exigem teste no Windows.

# Validação do Lume Desktop 6.0.0

## Ambiente e evidência

Linux x64, código base `c62d39a`, alterações locais sem publicação. Logs desta execução em `/workspace/scratch/lume6/`. Compilação usa `PKG_CONFIG_PATH=/workspace/scratch/lume-native/lib/pkgconfig`, `CARGO_PROFILE_DEV_DEBUG=0`, `CARGO_PROFILE_TEST_DEBUG=0` e `CARGO_INCREMENTAL=0` para as dependências de áudio e o espaço disponível.

Antes das mudanças: `cargo check --workspace --locked` passou; `cargo fmt --all -- --check` já falhava com diferenças extensas em arquivos existentes. Logs `baseline-check.log` e `baseline-fmt.log`. A formatação global não foi aplicada para evitar reescrever o projeto inteiro. Os módulos novos foram formatados.

## Comandos e resultados

Executar a partir de `desktop/`:

| Comando | Resultado |
| --- | --- |
| `cargo check --workspace --locked` | Passou (`verified-check.log`). |
| `cargo test --workspace --locked` | Ver `verified-tests.log`; inclui doctests. **472 testes passaram, 0 falharam, 24 ignorados**, antes da extensão posterior da aba web YouTube. |
| `cargo clippy --workspace --all-targets --locked` | Passou (`verified-clippy.log`). Duas falhas anteriores nos testes de permissões foram corrigidas; avisos preexistentes permanecem. |
| `cargo fmt --all -- --check` | Falha de formatação global continua; `final-fmt.log`, comparável à falha registrada antes das edições. |
| `cargo test --offline --locked -p rustify --features lab --no-run` | Build do laboratório passou (`lab-build3.log`); artefato de teste Linux, não pacote de distribuição. |
| `python scripts/validate-desktop-config.py` | Sem cliente oficial: informa modo visitante. Quatro casos sintéticos de validação passaram: cliente instalado, tipo incorreto, JSON inválido e limite de tamanho. |
| `git diff --check` | Sem erros de whitespace na revisão local. |

## Regressões cobertas

- `late_profile_a_never_replaces_b_or_another_service`: B chega antes de A; resposta A é descartada por requisição, serviço ou geração. Teste da decisão usada no handler real, sem servidor de identidade.
- `avatar_cache_is_separate_for_accounts_and_services`: mesma URL em contas/serviços diferentes não usa a mesma chave de avatar; namespace não integra o endereço HTTP enviado.
- `legacy_session_migrates_without_requiring_new_tokens`: sessões antigas sem ID/avatar continuam desserializando.
- `channel_avatar_accepts_public_google_hosts_only` e `loopback_requires_exact_path_and_state`: miniaturas e retorno de login, incluindo parâmetros duplicados.
- `fallbacks_keep_cover_until_last_resort_and_stop_on_acceptance`: formatos e ordem exata do Discord; cinco rejeições no máximo, uma tentativa em falha de transporte.
- Testes existentes de Listening, pausa sem timestamps, fontes Spotify/YouTube, links públicos e rejeição do ID upstream preservados.
- `ambient_preferences_migrate_without_losing_existing_service_data`, `random_never_repeats_and_stays_in_bounds`, `scenes_are_bounded_at_all_qualities`.
- `interrupted_settings_write_keeps_previous_preferences`: arquivo temporário incompleto não substitui as preferências anteriores. Testes existentes de backup, snapshots e cache preservados.
- `desktop_update_ignores_android_and_chooses_newer_verified_asset`, `compares_versions`: seleção 5.0.5-pc.4 → 6.0.0-pc.1, rejeição de downgrade e ausência de checksum. Testes de recuperação de atualização existentes incluídos.

Esses testes não substituem login/renovação reais, um teste completo de API simulada, transporte named pipe no Windows ou validação visual do cartão.

## Tentativa gráfica isolada

`lab::walk::lume6_candidate_screens` foi preparado para os dois temas em PT-BR e escalas 100%, 125%, 150% e 200%, com capturas de Aparência e Discord. A execução usou perfil descartável, imagens de cores sólidas e `unshare --user --map-current-user --net`, sem rede e sem reprodução de música.

Resultado: falhou na criação do renderizador com `No suitable graphics adapter found`. Registro em `screens.log`. Nenhuma captura foi produzida; não há aceite visual. O teste lab de fundo/seek foi adaptado ao relógio novo e compilou, mas sua execução também requer GPU.

Não há medição representativa de CPU, GPU, memória, p95 ou falhas de áudio. Não foram atribuídos valores estimados.

## Windows e serviços

O workflow oficial é `.github/workflows/desktop-windows.yml`, executado em `windows-latest`. Ele exige uma tag desktop e publica o resultado; não foi disparado nesta etapa, cujo escopo proíbe publicação e alteração externa. O ambiente local tem o target Rust GNU Windows, mas não o compilador MinGW necessário. Portanto não há `.exe` 6.0.0 nem checksum de distribuição.

Faltam: configuração oficial Google e contas de teste autorizadas; Application ID Lume e Discord Desktop; Windows 10/11; adaptador gráfico; medições comparáveis e execução do fluxo completo do atualizador. Os testes ignorados da suíte exigem integração/ambiente próprio e não foram contabilizados como sucesso.

## Extensão posterior: YouTube dentro do Lume

A aba Windows passa a carregar o site oficial em WebView2, com Home, pesquisa, inscrições e entrada Google. O perfil próprio do WebView fica em `youtube-webview` no diretório de dados. O Lume não extrai cookies desse perfil nem os transfere para o backend nativo. Isso permite a jornada web, mas **não comprova nem conclui o login Google na biblioteca nativa**. Google pode recusar autorização em navegador incorporado; esse comportamento precisa ser validado em Windows. Não foi implementado contorno dessa recusa.

A navegação principal aceita somente HTTPS em hosts exatos do YouTube/Google. Pop-ups são bloqueados. Nenhuma reprodução protegida foi buscada ou executada nesta validação. Não há garantia de ausência de anúncios; o player oficial aplica as condições da conta.

As verificações silenciosas a cada seis horas e o diálogo de adiar/instalar já existiam em `shell.rs` e `updater.rs` e foram preservados. O polling acontece com o app desenhando; a execução minimizada por longos períodos ainda precisa ser validada.

## Integração posterior: sessão nativa, avatar e presença de vídeo

A suíte completa passou com **475 testes, 0 falhas e 24 ignorados** (`final-integrated-tests.log`). O transporte Discord teve oito testes aprovados e um teste real ignorado (`lume-discord-id-tests.log`), incluindo ping e fallback sobre sockets simulados. Três testes de navegação e metadados de vídeo passaram (`web-video-presence-tests.log`). O Clippy passou com avisos existentes (`final-presence-clippy.log`).

O endpoint público Discord confirmou que `1587191792527482924` pertence à aplicação `lume`; ela não possui ícone cadastrado. Esse ID foi incorporado como padrão. A chave pública fornecida não é necessária no IPC. Essa consulta não confirma a apresentação real do cartão.

A compilação Windows do candidato `961654e` passou no run `52369855605`; artefato `18080738093`. Não confundir com o executável anterior `e027590`, que não tem essas correções. A validação real de Google/YouTube/Discord continua pendente; o player independente sem anúncios não está implementado.
