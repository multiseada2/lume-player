# YouTube Music no Lume Desktop

A referência Flow v3.0.5 é um aplicativo Android sob GPLv3. O Lume Desktop usa licença MIT. A integração usa ideias de arquitetura e implementações próprias em Rust. Nenhum código novo do Flow foi incorporado.

| Área | Flow v3.0.5 | Lume Desktop |
| --- | --- | --- |
| Reprodução | Media3 e ExoPlayer, separados da interface | Worker Rust, fila e controles multimídia existentes. O vídeo no Windows usa o player oficial do YouTube em WebView2. |
| Fila e cache | Fila Android, pré-carga, cache Media3 e tratamento de erros no gerenciador do player | A fila por serviço, a pré-carga e a recuperação existentes continuam no worker. O player de vídeo mantém o buffer administrado pelo YouTube. |
| Recomendações | Modelos locais de histórico, memória de canais e preferências | Pontuação por frequência e recência no histórico do YouTube Music, com peso para favoritos e diversidade de artistas. Usa as faixas disponíveis na página inicial. |
| Conta | A navegação anônima e o serviço de reprodução são separados da interface de conta | O modo visitante funciona sem cliente OAuth. O vínculo opcional usa o navegador padrão e o cliente Desktop importado em Configurações. |
| Biblioteca | Histórico e biblioteca locais | Favoritos locais, playlists criadas a partir dos favoritos e importação e exportação de playlists JSON na Biblioteca. |

No Windows, o JSON OAuth importado e a sessão usam a proteção DPAPI do Lume. Para vincular a conta, use um cliente OAuth de computador de um projeto que tenha a YouTube Data API v3 habilitada. O player oficial controla a publicidade e as permissões de incorporação.
