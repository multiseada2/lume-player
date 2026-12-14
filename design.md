# LUME — Brand & Product Design System V3.1

**Tipo:** rebrand completo de produto digital, Android nativo  
**Produto:** Lume Player  
**Plataforma:** Kotlin + Jetpack Compose  
**Referências:** `docs/design-reference/`  
**Regra:** esta especificação substitui decisões visuais inconsistentes anteriores, mas não autoriza apagar funcionalidades ou reescrever a arquitetura sem auditoria.

---

## 1. Estratégia de marca

### Ideia central

**Lume transforma música em atmosfera.** A marca deve transmitir precisão sonora, calor, intimidade e sofisticação. Não deve parecer um template genérico de player, um dashboard SaaS ou uma colagem de tendências de interface.

### Personalidade

- Cinematográfica, mas contida.
- Técnica, mas simples de usar.
- Sensorial, sem exagero de efeitos.
- Premium, sem imitar Spotify, Apple Music ou YouTube Music.
- Expressiva por meio da capa e do movimento, não por excesso de cartões e gradientes.

### Posicionamento visual

Preto profundo + âmbar/champagne + vidro translúcido pontual + imagens musicais reais. A cor da capa pode criar uma atmosfera de fundo contextual, mas não deve substituir a identidade do Lume.

### Nome e voz

Manter **LUME** como nome principal e **Lume Player** como nome descritivo. Não renomear pacote, applicationId ou produto sem aprovação explícita. Textos em português brasileiro, naturais, objetivos e sem microcopy robótica.

---

## 2. Sistema de identidade

### Símbolo principal

A referência `01-brand-symbol-glass-play-waveform.jpg` define o núcleo da marca: um triângulo de play translúcido, com aparência de cristal lapidado, atravessado por barras verticais de waveform em âmbar.

Refinar a ideia para uma marca reproduzível em vetor:
- geometria triangular equilibrada e reconhecível em 24 px;
- espessura de vidro consistente, sem reflexos aleatórios;
- waveform simétrica e com número limitado de barras;
- highlights controlados, sem glow estourado;
- leitura forte em monocromático;
- silhueta exclusiva, sem parecer ícone de botão play genérico.

### Assinaturas

1. **Símbolo:** launcher, notificação, favicon e avatar.
2. **Wordmark:** `LUME` em caixa alta, espaçamento óptico moderado e construção geométrica limpa.
3. **Lockup:** símbolo + LUME; “PLAYER” pode aparecer pequeno quando o contexto exigir.
4. **Monocromática:** branco ou âmbar sólido para aplicações pequenas.
5. **Negativa:** versão clara para superfícies escuras; versão escura para fundos claros.

### Entregáveis da marca

- Ícone adaptativo Android (foreground e background separados).
- Splash screen vetorial, sem imagem pesada e sem slogans.
- Wordmark SVG/vector drawable.
- Símbolo monocromático.
- Versão compacta para notificações.
- Pequena animação de entrada opcional: waveform acende em sequência e o triângulo revela o símbolo; respeitar preferência de movimento reduzido.

Não gerar logo aleatória com IA e encaixá-la no app. A marca precisa ser desenhada com regras geométricas e revisada em tamanhos reais.

---

## 3. Paleta de cores

| Token | HEX | Função |
|---|---|---|
| `LumeBlack` | `#050506` | Fundo AMOLED principal |
| `LumeInk` | `#0B0C0E` | Fundo secundário |
| `Graphite` | `#151619` | Superfícies de apoio |
| `GraphiteRaised` | `#202124` | Painéis elevados |
| `GlassTint` | `#29231F` | Vidro quente, usado com transparência |
| `Amber` | `#F3A35B` | Cor principal de ação |
| `AmberBright` | `#FFC078` | Destaque pontual e progresso |
| `Champagne` | `#F5D8B4` | Highlight de marca |
| `TextPrimary` | `#F5F3F0` | Texto principal |
| `TextSecondary` | `#AAA6A1` | Texto secundário |
| `TextMuted` | `#77736F` | Informação auxiliar |
| `Divider` | `#2A2928` | Separadores |
| `Success` | `#67B88A` | Confirmações |
| `Warning` | `#E7B56B` | Avisos |
| `Error` | `#E27B72` | Erros |

### Regras de cor

- Preto e grafite ocupam a maior parte da interface; âmbar é acento, não preenchimento universal.
- No máximo uma cor de destaque primária por estado visual. Verde/vermelho/amarelo ficam reservados a feedback semântico.
- Não colorir aleatoriamente cada serviço com uma paleta diferente. Serviços podem ter um pequeno identificador de origem, mas o shell do Lume continua consistente.
- A paleta extraída da capa só altera atmosfera/iluminação contextual, com saturação e opacidade limitadas.
- Suportar contraste legível, daltonismo e fontes ampliadas.
- Tema claro só deve existir se receber um tratamento de marca completo; não basta inverter preto e branco automaticamente.

---

## 4. Tipografia e iconografia

### Tipografia

- Usar uma família sans-serif coesa, preferencialmente `sans-serif` nativa/Roboto enquanto não houver licença e assets de uma fonte customizada.
- Hierarquia editorial clara: título de tela, título da faixa, artista, título de seção, metadados e rótulo auxiliar.
- Números de tempo, bitrate, tamanho e progresso devem usar alinhamento tabular quando possível.
- Caixa alta e tracking são reservados à marca e a pequenos overlines, nunca a blocos longos.
- Não usar fonte condensada decorativa para metadados.

### Ícones

- Uma família consistente de ícones vetoriais, mesmo peso visual, tamanhos e preenchimento.
- Não misturar emoji, Material Icons preenchidos, outline aleatório e ícones de bibliotecas diferentes na mesma barra.
- Ícones de serviço só aparecem onde agregam informação de origem.
- Todos os ícones interativos têm descrição acessível e alvo mínimo de 48 dp.

---

## 5. Forma, layout e materiais

### Grid

- Base de 4 dp; escala recorrente: 4, 8, 12, 16, 20, 24, 32 dp.
- Usar alinhamento consistente nas margens de cada tela.
- Evitar conteúdo espremido para caber numa tela de referência de proporção específica.
- Respeitar status bar, navigation bar, display cutout, teclado e gestos.

### Raios

- 8–12 dp: pequenos controles e campos.
- 14–18 dp: linhas com artwork e painéis compactos.
- 20–26 dp: superfícies de destaque.
- Pills apenas para navegação, controle de reprodução ou agrupamentos que realmente pedem esse formato.

### Glass

O vidro é uma assinatura, não o material padrão de tudo.
- Usar no mini-player, barra inferior e cluster de controle do Now Playing.
- Fundo translúcido, borda fina, highlight superior e sombra curta.
- Não colocar blur em toda a tela nem em listas longas.
- Fallback sólido para dispositivos modestos e para reduzir consumo.
- Opacidade e blur devem responder às configurações reais do usuário.

### Camadas

No máximo três níveis visuais por tela: fundo, conteúdo principal e elemento flutuante. Não criar cartões aninhados sem motivo.

---

## 6. Direção de arte por tela

### Home

Usar `02-home-amoled-amber.jpg` como guia de composição:
- marca pequena e discreta;
- saudação/título com hierarquia forte;
- atalho de configurações e ação de shuffle;
- “Ouvidas recentemente” em trilho horizontal com capas reais;
- favoritos/mais ouvidas em lista compacta e escaneável;
- Spectrum global como detalhe atmosférico, não como cabeçalho gigantesco obrigatório;
- mini-player persistente acima da navegação inferior;
- navegação com rótulos claros e estado selecionado âmbar.

A Home deve mostrar conteúdo real e útil. Nunca inventar número de reproduções, playlists, artistas ou títulos para preencher espaço.

### Now Playing

Usar `03-now-playing-immersive.jpg` como direção:
- capa grande quadrada e nítida, com raio moderado;
- atmosfera luminosa derivada da capa com intensidade limitada;
- título e artista claramente legíveis;
- favorito com estado real;
- scrubber com posição/tempo reais e seek funcional;
- controles de shuffle, anterior, play/pause, próximo e repeat;
- fila, letras, saída de áudio e equalizador em posições previsíveis;
- estados de loading, buffering, erro e fonte externa distintos;
- não exibir badge de qualidade/Hi-Res se a origem não fornecer metadado verificável.

### Mini-player

- Capa pequena, nome e artista com truncamento correto.
- Play/pause e próxima faixa funcionais.
- Progresso fino.
- Uma única superfície flutuante ou docked conforme preferência.
- Tocar abre Now Playing; controles não podem acionar a tela por engano.

### Biblioteca

- Layout lista/grade selecionável e efetivamente aplicado.
- Álbuns, artistas, pastas, faixas, favoritos e playlists com navegação consistente.
- Ordenação e filtros visíveis, sem menus escondidos demais.
- Capa ausente usa placeholder proprietário do Lume.
- Listas grandes devem manter scroll position ao retornar.

### Spotify e YouTube Music

- Identidade global Lume, com estado de serviço inequívoco.
- Diferenciar catálogo, biblioteca, autenticação e reprodução.
- Exibir status “Conectado”, “Precisa reconectar”, “Indisponível” ou “Reprodução controlada no app oficial”, conforme o estado verdadeiro.
- Não fazer a aba de um provedor parecer outro aplicativo inteiro.
- Se não houver reprodução in-app oficialmente disponível, oferecer ação clara e honesta para abrir o serviço externo.

### Busca

- Busca unificada com chips/abas por origem, sem misturar resultados.
- Debounce, cancelamento de requisições, histórico opcional e estado vazio útil.
- Indicar quando o resultado é local, catálogo remoto ou apenas link.
- Filtros e ordenação sem sobrecarregar o topo.

### Editor de metadados

Usar `04-metadata-editor.jpg`:
- capa maior e duas ações claras: buscar capa / galeria;
- campos com labels permanentes;
- seção avançada recolhível para tags extras;
- diferença explícita entre salvar no banco do app e escrever no arquivo;
- backup, confirmação e resultado verificável;
- edição em lote com indicação dos campos que serão alterados.

### Configurações

- Categorias com descrições curtas e ícones consistentes.
- Separar Aparência, Player, Áudio, Biblioteca, Serviços, Dados/Armazenamento, Privacidade, Backup e Sobre.
- Cada opção precisa ter explicação e efeito real.
- Se um recurso depende de hardware, Premium, permissão, API ou outro app, explicar a dependência junto da opção.
- Preview em tempo real para tema, acento, mini-player, Now Playing e Spectrum.
- Botão restaurar padrão com confirmação e escopo claro.

---

## 7. Spectrum e visualização de áudio

O Spectrum é parte da identidade visual e deve ser um componente global reutilizável.

- Disponível na Home, Biblioteca, Busca, Spotify, YouTube Music e Now Playing, conforme preferência de exibição por local.
- Durante áudio local reproduzido pelo Media3, usar uma fonte real de dados de áudio quando permitida e compatível com o dispositivo.
- Em reprodução delegada a outro aplicativo, não fingir análise do áudio: usar apenas animação ambiental baseada no estado da música e rotular internamente como modo estimado.
- Modos visuais: barras verticais, waveform linear, pontos discretos e modo desligado.
- Intensidade, altura, sensibilidade e visibilidade devem produzir efeito observável.
- Otimizar para 30/60 fps conforme dispositivo; pausar quando a tela não estiver visível ou o player estiver parado.
- Não usar um loop de recomposição Compose a cada frame; preferir desenho otimizado e estado isolado.

---

## 8. Design tokens e componentes Compose

Centralizar tokens e evitar valores hardcoded espalhados:
- `LumeColors` / `LumePalette`
- `LumeTypography`
- `LumeSpacing`
- `LumeShapes`
- `LumeMotion`
- `LumeElevation`

Componentes a consolidar (reutilizar os existentes quando adequados):
- `LumeBrandMark`, `LumeWordmark`
- `LumeArtwork`, `ArtworkPlaceholder`
- `LumeSpectrum`
- `LumeGlassSurface`, `LumeGlassPill`
- `LumeMiniPlayer`
- `LumePlaybackControls`
- `LumeTrackRow`, `LumeAlbumTile`
- `LumeSectionHeader`
- `LumeBottomNavigation`
- `LumeSettingRow`, `LumeSettingSlider`, `LumeSettingChoice`
- `LumeServiceConnectionState`
- `LumeEmptyState`, `LumeErrorState`, `LumeLoadingState`

---

## 9. Movimento e microinterações

- Transições funcionais de 140–240 ms como padrão, sem animação ornamental em cada elemento.
- Usar shared transition de artwork apenas se estável e sem custo excessivo.
- Mini-player expande para Now Playing sem recriar o player ou perder a fila.
- Feedback tátil em ações significativas, com preferência de desativação.
- Respeitar configurações do sistema de animação/redução de movimento.
- Não animar Skeleton para sempre quando uma requisição falha.

---

## 10. Acessibilidade e estados

- Alvos mínimos de 48 dp.
- TalkBack: títulos, estado e ação corretamente descritos.
- Contraste suficiente em glass e fundos derivados da capa.
- Suportar fontes ampliadas, largura estreita, rotação e navegação por teclado quando aplicável.
- Todos os fluxos têm estados de carregamento, vazio, erro, offline, permissão negada e sucesso.
- Não depender exclusivamente de cor ou animação para comunicar estado.

---

## 11. Regras anti-“AI slop” — obrigatórias

O resultado não pode parecer uma interface gerada por prompt e montada sem direção de arte.

**Não fazer:**
- cartões arredondados para absolutamente tudo;
- gradientes aleatórios, glow exagerado, glass em toda superfície ou blur constante;
- layouts repetidos de “título + subtítulo + três cards” em todas as telas;
- barras de navegação com ícones de estilos diferentes;
- badges, chips e pills sem significado;
- números falsos, nomes fictícios, álbuns inventados ou estados simulados;
- placeholders genéricos em vez de conteúdo de domínio real;
- texto de interface prolixo ou com tom de marketing artificial;
- ilustrações genéricas de banco de imagens;
- animações que não reforçam hierarquia ou ação;
- componentes Material padrão sem tratamento de marca;
- excesso de bordas e sombras simultâneas;
- usar a mesma composição em telas com objetivos diferentes.

**Fazer:**
- definir uma intenção visual específica para cada tela;
- criar hierarquia tipográfica e ritmo de espaçamento antes de adicionar decoração;
- usar capas reais da biblioteca e imagens licenciadas/fornecidas;
- reservar o âmbar para ações, estados e assinatura;
- limitar cada tela a um ou dois momentos visuais memoráveis;
- ajustar alinhamento óptico, tamanhos, cortes de texto e densidade;
- revisar telas em capturas reais de vários dispositivos;
- remover elementos que não aumentem clareza, identidade ou utilidade.

---

## 12. Critérios de aceitação do rebrand

O rebrand só pode ser considerado concluído se:
1. Todas as telas principais compartilham a mesma identidade.
2. Home, Now Playing, mini-player, biblioteca, busca e configurações parecem partes do mesmo produto.
3. Spotify e YouTube Music usam o shell visual do Lume, com status de integração verdadeiro.
4. Logo, wordmark, ícone do app e splash usam o mesmo desenho.
5. Personalização altera a interface imediatamente e continua após reiniciar.
6. Spectrum global respeita origem real/estimada e desempenho.
7. Screenshots reais foram revisadas em tela pequena e grande.
8. Não há componentes decorativos sem ação ou controles sem efeito.
9. Nenhum dado de demonstração é apresentado como dado real.
10. O APK compila e os fluxos principais passam nos testes definidos.
