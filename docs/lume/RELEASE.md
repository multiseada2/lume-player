# Lume 4.0.0-square05 · Android ARM64

Baixe **Lume-4.0.0-square05-arm64.apk** em Assets. Requer Android 8 ou superior e processador ARM64. A revisão 87 atualiza a square04 sem desinstalar e mantém o pacote `com.joao.lume.square` e a assinatura Android Debug das edições anteriores.

## Novidades

- O perfil Desempenho usa uma camada a menos na transição entre a capa estática e os painéis. A película de fundo escurece em 200 ms.
- O player reaproveita os dados da fila entre atualizações. No Spotify, o Soloist envia o primeiro avanço imediatamente e agrupa os seguintes por 100 ms, antes 250 ms.
- O player web tenta avançar direto quando a fila do Spotify corresponde à do Lume. Se a confirmação demorar mais de 1,6 s e o pedido continuar ativo, o Lume tenta reenviar a fila.

## Testes e limites

Passaram 113 testes unitários e a verificação isolada de envio de comandos com o SDK simulado. No emulador, a atualização preservou a faixa pausada e dois avanços seguidos no YouTube Music levaram à faixa esperada.

Ao alternar entre Capa e Efeitos, a mediana por quadro ficou entre 69 e 81 ms em três rodadas, ante 150 ms na square04. Ainda houve quadros atrasados. O teste usou renderização por software e não mede a latência de áudio do Spotify.

Faltam testes com conta Spotify, áudio em aparelho físico e telas de 120 Hz. O lint registra 58 erros de tradução. Integrações não oficiais podem sofrer interrupções ou restrições de conta.

**SHA-256 do APK** `df3fb9e28acf1c344993991514266cc5135d1f57d31a90173c4218813ffdab12`
