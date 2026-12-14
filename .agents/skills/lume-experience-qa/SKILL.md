---
name: lume-experience-qa
description: >-
  Executa QA funcional do Lume: fluxos ponta a ponta, navegação Back, estado,
  configurações, persistência, player, integrações, acessibilidade, screenshots
  e regressões. Use antes de declarar feature concluída ou gerar release. Não
  use para ideação de identidade visual sem implementação.
---

# Lume Experience QA

## Regra

Uma feature só está pronta quando o fluxo real funciona e existe evidência de teste. Tela renderizada, botão clicável ou APK compilado não são critérios suficientes.

## Matriz de aceitação

Para cada função, registrar:
- pré-condições;
- ação executada;
- resultado esperado;
- resultado observado;
- teste automático/manual;
- evidência (log, screenshot, vídeo, teste);
- pendências e dependências externas.

## Navegação

Executar estes fluxos em sequência:
1. Home -> Settings -> categoria -> subcategoria -> Back -> categoria -> Back -> Home.
2. Abrir Settings a partir de cada aba e retornar à mesma aba.
3. Usar botão visual de voltar, gesto Android e botão system back.
4. Abrir OAuth, voltar pelo callback e conferir que o Lume não reinicia nem perde a aba.
5. Abrir editor, galeria e busca de capa; voltar sem descartar alterações acidentalmente.
6. Rotacionar/recriar Activity ou usar process recreation quando possível.

Verificar se `BackHandler` de overlays, sheets e categorias está concorrendo. Investigar o state source atual antes de introduzir Navigation Component.

## Configurações

Criar inventário completo. Para cada campo:
- mudar a preferência;
- verificar efeito no componente correto imediatamente;
- navegar para outra tela;
- reabrir Settings;
- fechar e reabrir o app;
- verificar que não voltou ao default.

Se uma setting não tiver efeito real, marcar como bug e remover da UI ou implementar. Não fingir suporte. Testar sliders em valores extremos e persistência de valores válidos.

## Reprodução

- abrir faixa local, play/pause, seek, próximo/anterior, shuffle/repeat;
- fila com 1 item, múltiplos itens, duplicados e item indisponível;
- mudar abas sem parar a música;
- minimizar app e testar notification/lockscreen;
- fone Bluetooth conectado/desconectado e AudioFocus/interrupções;
- finalizar/reabrir app e retomar ou parar conforme preferência;
- falhas de decoder, arquivo ausente, stream offline e buffering;
- confirmar que UI, MediaSession e Notification mostram a mesma faixa/estado.

## Integrações externas

Testar estados separados: não instalado, instalado sem login, conectado, token expirado, rede offline, escopo negado, callback cancelado, serviço sem suporte de playback. Não mascarar estado como “tocando”.

## Visual QA / Anti-slop

Usar a skill `lume-creative-direction`. Capturar screenshots reais de todas as telas em:
- dispositivo estreito;
- tamanho padrão;
- fonte ampliada;
- tema e acento alternativos quando suportados.

Revisar cortes, overflow, contraste, alinhamento, scroll, teclado, system bars, hit targets e estados vazios/erro. Comparar com `design.md` e referências.

## Pipeline

Executar scripts/comandos disponíveis no repositório; normalmente:
- `./gradlew test`
- `./gradlew lint` se configurado
- `./gradlew :app:assembleDebug`

Não alterar build só para mascarar warnings. Registrar comando exato e resultado. Não afirmar teste físico se foi só em emulador.
