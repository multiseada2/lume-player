# Lume 4.0.0-square04 · Android ARM64

**Instalação** — Baixe o arquivo Lume-4.0.0-square04-arm64.apk em Assets. Requer Android 8 ou superior e processador ARM64. A revisão 86 atualiza a square03 sem desinstalar. O pacote com.joao.lume.square mantém a assinatura Android Debug das edições anteriores.

## Novidades

- Spotify e YouTube Music agora guardam filas e posições separadas. Ao mudar de fonte, o Lume pausa o player anterior e restringe os controles do Spotify Connect ao Spotify.
- O Media3 pode antecipar em memória até 4 segundos da faixa seguinte no YouTube Music. Em rede tarifada ou com pouca memória, o alvo cai para 1,5 segundo. Para arquivos locais, são 2 segundos. O Spotify mantém o buffer do próprio motor.
- O nome do serviço ganhou contraste sobre a capa. O painel da faixa e a barra do mini player acompanham a paleta do álbum.

## Validação e limites

Passaram 109 testes unitários. No emulador Android, a troca do YouTube Music para o Spotify sem login e de volta restaurou a faixa pausada na posição correta. A latência entre músicas ainda varia. A reprodução com Spotify Premium, o áudio em aparelho físico e a fluidez a 120 Hz ainda precisam de validação. O lint registra 58 erros de tradução.

**SHA-256 do APK** `25101aaaa008e1a6e62a1c7cbd5a0ec05a0f97190a3d9ebde23db99689df74e4`

O arquivo Lume-Android-4.0.0-square04-source.zip contém o projeto Android, as licenças e as instruções de compilação. Edição baseada no [Square 2.13.1](https://github.com/Lelonio/Square/tree/v2.13.1) de Lelonio.
