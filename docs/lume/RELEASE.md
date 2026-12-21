# Lume 5.0.0 · Android ARM64

Baixe **Lume-5.0.0-arm64.apk** em Assets. Requer Android 8 ou posterior, ARM64. A revisão 88 mantém o pacote e o certificado Android Debug da square05. Instale por cima da versão anterior para manter os dados.

## O que mudou

- **Retomada de filas longas.** A janela de 200 itens acompanha a música atual em filas sem permutação. Corrige o caso em que a faixa 251 voltava como faixa 200. Uma fila já truncada pela versão antiga não pode ser reconstruída automaticamente.
- **Spotify.** Uma rejeição do avanço pelo player web agora pode iniciar a recuperação imediatamente. O limite de 1,6 s permanece quando não há resposta. A troca de catálogo invalida atualizações pendentes de Connect.
- **Controles e sessão.** Ajustes na liberação dos players, no retorno dos fones, nas conexões atrasadas, nos comandos externos e na reconexão após queda da rede.
- **Interface.** Transição de 160 ms no escurecimento do perfil leve, alvos maiores nos controles de capa, indicação de seleção para leitores de tela e atualização das letras por faixa e catálogo.
- **Biblioteca e idiomas.** Nova leitura dos arquivos locais ao retornar à biblioteca, tratamento de permissões e 359 traduções distribuídas por 11 idiomas.

## Verificação

117 testes unitários passaram. O teste JavaScript confirmou o envio e a rejeição simulada do comando. A compilação ARM64 e o lint passaram com 874 avisos e 10 sugestões. O emulador confirmou a retomada após atualização, mudança de letra e troca entre YouTube Music e Spotify sem login. O Spotify retornou à tela de entrada e o YouTube recuperou a faixa pausada.

Ainda há quadros atrasados no emulador. Faltam ensaios com Spotify autenticado, segundo dispositivo Connect, Bluetooth, som real, telefones básicos e telas físicas de 120 Hz. As integrações não oficiais podem sofrer restrições. Consulte [o plano e as pendências](https://github.com/multiseada2/lume-player/blob/v5.0.0/android/docs/LUME5_PLAN.md).

**SHA-256 do APK** `6fc843c943eb99b1800cdca1f164fbad482793aeb0e0fcf30c3325e53dfb9818`
