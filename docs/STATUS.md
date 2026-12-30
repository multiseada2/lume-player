# Lume · roteiro por plataforma

O [LUME 6.1 para Windows](https://github.com/multiseada2/lume-player/releases/tag/v6.1.0-pc.1) é a referência visual atual. A última distribuição Android documentada é a [5.0.0, revisão 88](https://github.com/multiseada2/lume-player/releases/tag/v5.0.0).

| Etapa | Estado | Próxima validação |
| --- | --- | --- |
| Assinatura Android | A compilação de distribuição exige o keystore configurado, o certificado histórico e adesão explícita ao modo legado. O build dev ainda aceita a própria chave de debug. | Confirmar que a compilação sem credenciais falha com o diagnóstico esperado e verificar um APK real com o certificado publicado. |
| Regressões da revisão 88 | A restauração de filas longas, a rejeição do avanço do Spotify Web SDK e o controller Media3 atrasado já têm correções registradas. | Preservar os cenários descritos no [plano Android](../android/docs/LUME5_PLAN.md). |
| Estabilidade Android | Spotify autenticado, segundo dispositivo Connect, Bluetooth, processo recriado, acessibilidade e desempenho em 60/120 Hz ainda precisam de evidência em hardware. | Medir a situação atual antes de redesenhar a interface. |
| Interface móvel | O Desktop 6.1 orienta as prioridades de navegação, aparência e estados. | Extrair tokens e estados do player. Adaptar mini-player, fila e letras ao Compose em etapas. |
| iOS | Cliente separado proposto. | Confirmar SDK Expo e toolchain vigentes, depois testar player básico, tela bloqueada e acessibilidade num build de desenvolvimento. |
