# Lume Player — Regras permanentes do workspace

- Antes de alterar código, leia `design.md` e as skills relevantes em `.agents/skills/`.
- Trate o trabalho como rebrand completo da marca Lume, não como ajuste isolado de uma aba.
- Nunca considere tela bonita como prova de funcionalidade: cada controle visível deve ter ação e teste.
- Não invente conteúdo, métricas, estado de conexão, qualidade de áudio ou sucesso de reprodução.
- Não substitua código real por mocks, stubs ou links externos sem identificar claramente a limitação.
- Não mude `applicationId`, package name, assinatura, schema do Room, dados do usuário ou IDs persistidos sem necessidade comprovada e migração testada.
- Mantenha o player local baseado em Media3 e serviço atual quando viável; não crie instâncias de Player por tela.
- Spotify/YouTube Music: diferencie catálogo e playback; só exponha recursos confirmados pela API/SDK ou implementação realmente testada.
- Toda configuração deve persistir, ser observável e alterar o componente correspondente. Remova ou marque como indisponível opções sem implementação.
- Preserve navegação, scroll, fila e estado de reprodução ao abrir/fechar configurações e trocar abas.
- Não use scraping, credenciais expostas, armazenamento inseguro de tokens, bypass de DRM/anúncios ou APIs privadas sem análise de risco, origem e permissões.
- Atualize `PROGRESS.md` e documentação com o que foi realmente alterado e testado.
- Ao final, informe testes executados, não executados e dependências de credenciais/dispositivo real. Nunca declare êxito sem evidência.
