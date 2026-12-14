---
name: lume-motion-design
description: >-
  Projeta e implementa animações premium, consistentes e performáticas no Lume:
  transições de tela, mini-player, artwork, glass, gestos, Spectrum, feedback
  tátil e motion tokens em Jetpack Compose. Use ao ajustar animações ou sensação
  de fluidez. Trabalha junto com lume-creative-direction e
  lume-performance-profiling.
---

# Lume Motion Design

## Objetivo

Criar movimento intencional, responsivo e com personalidade. Animação não pode atrapalhar leitura, atrasar ação nem consumir bateria continuamente.

## Referências

- Square: material contínuo e coerente entre controles, mini-player, tabs, sheets e menus; glass ajustável; modo leve para aparelhos lentos.
- Lume: identidade preta AMOLED e âmbar/champagne.
- Material motion e princípios Android: continuidade espacial, feedback imediato, hierarquia, previsibilidade e redução de movimento.

## Motion tokens sugeridos

Definir em um único local:
- `quick`: 100–140 ms (feedback pequeno);
- `standard`: 160–220 ms (seleção, fade, pequenos deslocamentos);
- `emphasized`: 240–320 ms (transições maiores, expansão do player);
- `spring`: parâmetros moderados, sem bounce exagerado.

Esses são valores iniciais; calibrar em aparelho real e medir. Não criar animações longas para ações que exigem resposta imediata.

## Animações prioritárias

1. **Mini-player -> Now Playing:** expansão contínua e espacial, preservando a mesma faixa e estado. Artwork pode compartilhar elemento se estabilidade Compose permitir.
2. **Artwork:** mudança de capa com crossfade discreto; sem zoom/pulse contínuo gratuito.
3. **Play/Pause:** transição clara de ícone e feedback háptico opcional.
4. **Queue:** inserir/remover/reordenar com animação de layout curta; não animar toda a lista em cada atualização.
5. **Tabs:** indicador selecionado suave, sem deslocar layout ou refazer a tela inteira.
6. **Glass:** shimmer/highlight apenas em mudanças ou interação; não renderizar reflexo animado permanente.
7. **Spectrum:** desenho direto em Canvas/graphics draw, frame pacing adequado, pausar invisível/estático; não atualizar o estado global da app em 60Hz.
8. **Sheets/dialogs:** fade + deslocamento curto, respeitando gesto de voltar e acessibilidade.

## Regras de desempenho

- Leia `lume-performance-profiling`.
- Evite `animate*AsState` em cada item de listas extensas sem necessidade.
- Não usar infinite animations em cada tile.
- Não animar múltiplos blur/shader layers simultaneamente.
- Use `remember` para Paths, Brushes, Paint e objetos custosos.
- Separar progress/spectrum ticks dos estados da página.
- Testar 60/90/120 Hz e devices mais modestos.
- Reduzir motion do sistema deve desativar/desacelerar movimentos não essenciais.
- Motion não pode bloquear gesto de swipe/back nem rolagem.

## Anti-AI-slop de motion

Não usar:
- bounce constante;
- brilho pulsante em cada botão;
- parallax exagerado em todas as capas;
- waveforms decorativas permanentes sem relação com música;
- transições diferentes sem lógica entre telas irmãs;
- delay artificial antes de responder ao toque.

## Review checklist

- O toque responde imediatamente?
- A animação comunica causa e efeito?
- A posição final é previsível?
- A animação respeita o movimento reduzido?
- A navegação pode ser interrompida/retomada?
- A animação continua correta quando o playback muda no meio?
- Houve aumento no frame time ou jank?
- Desliga em background/offscreen?

Definition of Done: animações coesas, curtas, fluidas, com desempenho medido em build adequado e fallback leve.
