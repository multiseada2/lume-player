# Lume · roteiro por plataforma

O [LUME 6.1 para Windows](https://github.com/multiseada2/lume-player/releases/tag/v6.1.0-pc.1) é a referência visual atual. A última distribuição Android documentada é a [5.0.0, revisão 88](https://github.com/multiseada2/lume-player/releases/tag/v5.0.0).

| Etapa | Estado | Próxima validação |
| --- | --- | --- |
| Assinatura Android | A compilação de distribuição exige o keystore configurado, o certificado histórico e adesão explícita ao modo legado. O build dev ainda aceita a própria chave de debug. | Confirmar que a compilação sem credenciais falha com o diagnóstico esperado e verificar um APK real com o certificado publicado. |
| Regressões da revisão 88 | A restauração de filas longas, a rejeição do avanço do Spotify Web SDK e o controller Media3 atrasado já têm correções registradas. | Preservar os cenários descritos no [plano Android](../android/docs/LUME5_PLAN.md). |
| Estabilidade Android | Spotify autenticado, segundo dispositivo Connect, Bluetooth, processo recriado, acessibilidade e desempenho em 60/120 Hz ainda precisam de evidência em hardware. | Medir a situação atual antes de redesenhar a interface. |
| Interface móvel | O Desktop 6.1 orienta as prioridades de navegação, aparência e estados. | Extrair tokens e estados do player. Adaptar mini-player, fila e letras ao Compose em etapas. |
| iOS | Cliente separado proposto. | Confirmar SDK Expo e toolchain vigentes, depois testar player básico, tela bloqueada e acessibilidade num build de desenvolvimento. |

## Medição de fluidez no Android

O relatório da revisão 88 registrou p50 de 73–77 ms e p95 de 101–113 ms ao alternar Capa e Efeitos com faixa pausada. A medição foi feita em emulador API 37 com renderização por software. Esses números não representam a taxa de quadros de um celular.

A Aura do player agora mantém a leitura da animação na etapa de desenho, atualiza a fase em até 30 quadros por segundo e interrompe o movimento quando a reprodução está pausada ou um painel está aberto. O impacto no tempo de quadro ainda precisa ser medido.

Use a versão dev em dois ensaios comparáveis, com o mesmo aparelho, taxa de atualização, faixa e estado de reprodução. Abra o player, zere a contagem com `python3 android/tools/measure-frames.py reset`, alterne entre Capa e Efeitos quatro vezes e capture com `python3 android/tools/measure-frames.py capture --output teste.txt`. Repita três vezes com cada versão. Em outro ensaio, mantenha uma capa sem imagem em reprodução e alterne entre a capa, a fila e os efeitos para medir a Aura. Compare p50, p95, quadros atrasados e a taxa efetiva da tela.

## Canal de atualizações Android

A candidata 5.0.1, revisão 89, liga o aviso de atualização à interface. O app consulta releases estáveis do Lume ao retornar ao primeiro plano e volta a consultar após seis horas de uso. A seleção exige um APK compatível com a arquitetura e ignora as tags de desktop. O adiamento vale para a versão exibida. A instalação ainda pede confirmação do Android.

A versão Android 5.0.0 já distribuída não conecta esse aviso à interface e contém a URL do Square. A primeira migração para o canal do Lume precisa de uma instalação manual da 5.0.1 assinada com a chave original. O build de distribuição verifica o certificado antes de gerar o APK. A assinatura e a publicação da 5.0.1 continuam pendentes.
