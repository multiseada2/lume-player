---
name: lume-creative-direction
description: >-
  Atua como diretor de arte do rebrand Lume Player, define identidade visual,
  hierarquia, composição e revisa interfaces para eliminar aparência genérica,
  excesso de glass/gradientes e padrões de AI slop. Use para redesign, branding,
  telas novas, revisão de screenshots e decisões visuais. Não use para depurar
  playback ou integrações sem impacto visual.
---

# Lume Creative Direction — Anti-AI-Slop

## Missão

Transformar o Lume em um produto musical visualmente autoral e coerente. O objetivo não é maximizar efeitos; é construir uma identidade reconhecível com poucas decisões bem executadas.

## Antes de desenhar

1. Leia `/design.md` inteiro e examine as imagens em `docs/design-reference/`.
2. Inspecione as telas reais e componentes atuais antes de propor novas composições.
3. Identifique a função principal da tela e a ação de maior prioridade.
4. Defina uma composição específica para essa tela; não reaplique o mesmo template de cards em todas as áreas.
5. Liste o que pode ser removido. Redesign bom também reduz ruído.

## Direção da marca

- Marca: LUME / Lume Player.
- Assinatura visual: símbolo triangular de vidro + waveform âmbar.
- Base: preto AMOLED, grafite, âmbar/champagne.
- Clima: musical, tátil, cinematográfico, preciso e sóbrio.
- Glass é acento de material em superfícies flutuantes, não o design inteiro.

## Anti-padrões a rejeitar

- “AI dashboard”: cabeçalho genérico, cartões repetidos, badges coloridos, estatísticas aleatórias.
- “Glassmorphism em tudo”: painéis translúcidos sobrepostos, blur constante, borda brilhante em cada item.
- Neon e gradiente aleatório sem motivo ligado à música.
- Tipografia misturada, tamanhos inconsistentes e ícones de famílias diferentes.
- Pills/chips para qualquer texto.
- Mock data, capas fictícias, contadores inventados ou CTA sem comportamento.
- Espaçamento irregular, alinhamento aproximado, texto truncado sem intenção e listas com densidade inconsistente.
- Efeitos de movimento que prejudicam leitura, bateria ou desempenho.

## Processo obrigatório de revisão

Para cada tela:
1. **Intenção:** qual é a tarefa dominante?
2. **Hierarquia:** o olho encontra primeiro a informação certa?
3. **Ritmo:** margens, espaçamento e densidade são consistentes?
4. **Material:** o glass, sombra e glow têm função ou são decoração?
5. **Identidade:** a tela parece Lume sem depender do logo?
6. **Autenticidade:** imagens e dados são reais ou estados de demonstração claramente indicados?
7. **Comportamento:** cada elemento visual representa uma ação/estado verdadeiro?
8. **Acessibilidade:** contraste, alvo de toque, fonte ampliada e TalkBack?

Se algum efeito não melhorar clareza, feedback ou identidade, remova-o.

## Avaliação por screenshot

- Capture Home, Biblioteca, Busca, Now Playing, Configurações, Editor, Spotify e YouTube Music em aparelho/emulador.
- Revise a tela inteira, não apenas um recorte bonito.
- Compare com as referências e verifique composição, não cópia literal de dados.
- Teste pelo menos uma tela estreita e uma tela alta; considere fonte do sistema ampliada.
- Revise light/dark mode se ambos forem mantidos.
- Corrija problemas visíveis de corte, alinhamento, hierarquia, densidade e navegação inferior.

## Regra de decisão

Prefira uma solução simples, bem alinhada e funcional a uma composição complexa que parece gerada automaticamente. No máximo um ou dois momentos visuais marcantes por tela. O restante deve apoiar a música e a navegação.

## Definition of Done

- identidade coerente entre telas;
- nenhum cartão ou badge gratuito;
- sem mock data apresentado como real;
- sistema de tipografia/cores/raios unificado;
- screenshots revisados;
- estado de loading/empty/error também desenhado;
- nenhum elemento decorativo atrapalha o uso.
