---
name: lume-compose-design-system
description: >-
  Implementa e mantém o design system do Lume em Kotlin e Jetpack Compose:
  tokens, componentes, navegação visual, responsividade, acessibilidade, temas,
  mini-player, Spectrum e personalização persistente. Use ao criar ou alterar UI.
  Não use para mudanças exclusivas de rede, OAuth ou banco sem reflexo visual.
---

# Lume Compose Design System

## Leitura obrigatória

Leia `design.md`, `AGENTS.md` e a skill `lume-creative-direction`. Inspecione `LumeTheme.kt`, `LumeSettings.kt`, `SettingsScreen.kt`, `LumeAppRoot.kt` e os componentes já existentes antes de criar outros.

## Princípios

- Tokens centralizados: cor, tipografia, espaçamento, forma, elevação e movimento.
- Não espalhar HEX, dp e duração de animação hardcoded por todas as telas.
- Reutilizar componentes quando têm o mesmo papel; não criar abstração genérica para tudo.
- Estado da UI deve vir de ViewModel/StateFlow e ser coletado com lifecycle-aware APIs.
- Animações não devem criar recomposições globais a cada frame.
- Lazy lists devem usar chaves estáveis e imagens com tamanho de decode adequado.
- Respeitar WindowInsets, teclado, gestos, status/navigation bars e layouts compactos.

## Personalização: fluxo obrigatório

Para cada preferência em `LumeSettings`:
1. Identifique o controle na Settings UI.
2. Identifique onde a preferência é persistida.
3. Identifique o componente que deve ler a preferência.
4. Conecte a preferência a esse componente.
5. Verifique atualização em tempo real sem reiniciar.
6. Verifique persistência após fechar e reabrir o app.
7. Adicione teste para o efeito ou para a persistência.

O repositório atual já possui `LumePreferencesRepository` com `StateFlow` e persistência JSON em `SharedPreferences`. Não migre para DataStore apenas por preferência tecnológica. Primeiro demonstre um problema real; qualquer migração precisa ter teste de leitura de dados antigos, fallback e rollback.

Não deixe toggles ou sliders sem efeito. Se a função não puder ser implementada, remova-a da UI ou mostre explicitamente “indisponível” com explicação.

## Navegação e back stack

A raiz atual usa estados booleanos para overlays como Settings e Now Playing. Não presumir que usa Navigation Compose. Trace o fluxo real antes de refatorar.
- Back fecha primeiro o nível mais interno (categoria, modal, sheet) e só depois o overlay.
- Fechar Settings retorna ao mesmo tab, scroll e estado anterior.
- Back na Home segue comportamento Android esperado; não encerra o app ao sair de um subnível.
- Activity result de OAuth/galeria/backup não deve reconstruir a tela em estado inicial.
- Usar `BackHandler` com prioridade correta e sem handlers concorrentes que capturem o evento errado.
- Testar botão visual, gesto de voltar e botão do sistema.

## Spectrum

Criar um componente único, configurável e compartilhado. O visualizador de sinal real só deve se conectar quando a fonte de áudio e a API Android permitirem. Não analisar nem capturar áudio de outro aplicativo sem autorização. Para fontes externas, apenas visual de estado estimado, sem rotular como análise real.

Pausar processamento quando o componente não está visível, estiver desabilitado, app em background ou player parado. Não coletar frequências em ViewModel de toda a árvore; isolar estado e desenho.

## Testes UI

- screenshots por tela e dimensões diferentes;
- fonte 1.0x e ampliada;
- Home -> Settings -> categoria -> voltar para categoria -> Home;
- mudança de tema/acento/layout/mini-player com feedback imediato;
- persistência após Activity recreation e cold start;
- acessibilidade de ícones, controles e foco.
