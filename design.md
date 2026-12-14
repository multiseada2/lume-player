# Lume Player V2 — Design System

**Status:** especificação visual para a evolução da V2  
**Plataforma:** Android, Kotlin + Jetpack Compose  
**Referências obrigatórias:** capturas de tela fornecidas pelo proprietário do projeto (home, Now Playing, editor de metadados e integração YouTube Music), além da marca Lume com símbolo triangular translúcido e waveform âmbar.

## 1. Direção de arte

Criar um player musical premium, escuro, minimalista e cinematográfico. A interface deve parecer um produto Android nativo bem acabado — não um dashboard web convertido em aplicativo.

Palavras-chave: **AMOLED, âmbar, vidro translúcido, áudio, contraste, precisão, calma visual**.

A identidade não deve ser substituída por gradientes roxos, neon, excesso de cartões ou elementos decorativos sem função.

## 2. Paleta

| Token | Valor | Uso |
|---|---:|---|
| `background` | `#050505` | Fundo principal AMOLED |
| `backgroundElevated` | `#0B0B0B` | Superfícies elevadas |
| `surface` | `#151515` | Linhas, listas e painéis |
| `surfaceGlass` | `#24211D` com 58–72% de opacidade | Elementos flutuantes de vidro |
| `accent` | `#F4A64A` | Ações primárias, progresso e seleção |
| `accentBright` | `#FFB85C` | Destaque pontual |
| `accentMuted` | `#9A6330` | Bordas e estados discretos |
| `textPrimary` | `#F5F5F5` | Texto principal |
| `textSecondary` | `#A7A7A7` | Metadados |
| `textTertiary` | `#777777` | Informação auxiliar |
| `divider` | `#292929` | Separadores |

Regras:
- O preto deve dominar a tela; âmbar é acento, não preenchimento universal.
- Não usar âmbar em todo ícone, texto e borda simultaneamente.
- Garantir contraste legível em brilho baixo.
- A cor dinâmica derivada da capa pode influenciar apenas a iluminação ambiente do Now Playing, sem alterar a identidade âmbar global.

## 3. Tipografia

- Usar a família sans-serif nativa do Android/Roboto ou a tipografia já configurada no projeto, desde que legível.
- Hierarquia clara: título de tela, título da faixa, artista, seção, metadados e rótulos.
- Evitar textos em caixa alta em excesso. Usar tracking aumentado apenas em pequenos overlines, como “NOW PLAYING”.
- Não reduzir fonte para acomodar conteúdo: reorganizar o layout primeiro.

## 4. Forma, espaçamento e superfícies

- Grid base de 4 dp; espaçamentos recorrentes de 8, 12, 16, 20 e 24 dp.
- Cantos: 12–16 dp para controles e linhas; 20–28 dp para superfícies grandes; círculos para ações icônicas.
- Bordas de vidro muito discretas, com highlight superior e sombra suave.
- O efeito glass deve ser reservado a elementos flutuantes importantes: mini-player, navegação inferior e cluster de controles do Now Playing.
- Não aplicar blur em toda a tela. Em aparelhos modestos, fornecer fallback sem blur.
- Evitar “card dentro de card”. Agrupar com espaçamento, divisores e hierarquia tipográfica.

## 5. Marca

O símbolo aprovado é um triângulo de play translúcido, com aparência de vidro/cristal, atravessado por barras de waveform âmbar. Fundo preto.

Aplicações:
- Ícone do launcher: simplificar o símbolo para continuar reconhecível em tamanhos pequenos.
- Splash screen: símbolo centralizado, fundo preto, sem slogan.
- Cabeçalho/identidade: versão completa com “LUME PLAYER” quando houver espaço.
- Não redesenhar a marca sem necessidade nem substituir por ícone genérico de play.
- Não inserir a logo em todas as telas de forma repetitiva.

## 6. Navegação e tela inicial

A tela inicial deve seguir a referência enviada:
- Cabeçalho discreto com marca “LUME PLAYER”.
- Saudação contextual e botão de configurações.
- Ação de shuffle como botão circular âmbar.
- Seção “Ouvidas recentemente” em carrossel horizontal com capa, título e artista.
- Seção “Favoritas do momento” em lista compacta com capa quadrada, título, artista e menu de contexto.
- Mini-player fixo acima da navegação inferior, com capa, faixa, artista, progresso e controles essenciais.
- Navegação inferior flutuante/translúcida, com ícones e rótulos: Início, Biblioteca, Spotify, YT Music e Busca (adaptar apenas se a navegação atual tiver restrições justificadas).

Não mostrar dados fictícios. Estados vazios, carregamento, erro e desconectado devem ser desenhados como estados reais do produto.

## 7. Now Playing

Seguir a referência de reprodução:
- Top bar com recolher, contexto “NOW PLAYING / Lume Player”, menu e fila.
- Capa quadrada grande, centralizada, com cantos arredondados.
- Iluminação ambiente âmbar suave derivada da capa; não usar glow excessivo.
- Título em destaque, artista/álbum abaixo e botão de favorito.
- Barra de progresso fina, âmbar, com thumb visível e tempos atual/total.
- Cluster de controles em superfície glass: shuffle, anterior, play/pause principal, próximo e repeat.
- Área inferior para dispositivo de saída, letras, fila e áudio/ajustes, conforme recursos realmente implementados.
- Controles devem refletir o estado real do motor de reprodução. Nunca animar “tocando” se o player estiver parado ou se o áudio estiver tocando em outro app.

## 8. Editor de metadados

Seguir a referência:
- Barra superior com voltar, título “Editor de metadados” e salvar.
- Capa em destaque.
- Ações “Buscar capa” e “Galeria”.
- Toggle explícito para gravar também no arquivo quando o formato e as permissões permitirem.
- Campos: nome da música, artista, álbum, gênero, ano; incluir álbum-artista, número da faixa/disco e compositor em área avançada se suportados.
- Botão primário âmbar “Salvar alterações”.
- Informar claramente se a alteração será salva apenas no banco do Lume ou escrita no arquivo original.
- Se escrita no arquivo falhar, preservar os metadados no banco e explicar o resultado; nunca afirmar que o arquivo foi alterado sem confirmação.
- Pesquisa de capa deve apresentar resultados com origem, prévia e confirmação do usuário. Não substituir automaticamente.

## 9. YouTube Music e Spotify

As telas dos serviços devem usar a mesma linguagem visual do app, mas diferenciar claramente:
- conectado / desconectado;
- conta autenticada / app instalado;
- busca disponível / reprodução disponível;
- reprodução no Lume / reprodução delegada ao aplicativo oficial.

Não representar uma integração externa como reprodução nativa. Exibir aviso claro quando o áudio estiver sendo reproduzido pelo app oficial.

## 10. Biblioteca e busca

- Lista compacta e eficiente, capas consistentes e metadados secundários.
- Filtros e ordenação acessíveis sem ocupar a tela toda.
- Busca com resultados agrupados por origem (Local, Spotify, YouTube Music), sempre identificados.
- Não misturar IDs, URLs ou filas de provedores diferentes.
- Capas ausentes devem ter placeholder consistente com a marca.

## 11. Movimento e feedback

- Animações curtas e funcionais, preferencialmente 150–250 ms.
- Usar animações para transições, expansão do mini-player, seleção e feedback de ações.
- Evitar animações contínuas pesadas, parallax excessivo ou blur animado de tela inteira.
- Respeitar `Animator duration scale` e reduzir movimento quando solicitado pelo sistema.
- Feedback tátil apenas em ações relevantes, com opção de desativar.

## 12. Acessibilidade e responsividade

- Alvos de toque de pelo menos 48 dp.
- Descrições de conteúdo para ícones e controles.
- Não depender somente da cor para indicar estado.
- Suportar fontes ampliadas, telas pequenas, orientação e insets do sistema.
- Não esconder controles atrás da barra de navegação ou do teclado.
- Verificar contraste e navegação por TalkBack.

## 13. Componentes Compose

Criar ou consolidar tokens e componentes reutilizáveis, sem reescrever a arquitetura:
- `LumeColors` / `LumePalette`
- `LumeTypography`
- `LumeSpacing`
- `LumeShapes`
- `GlassSurface` / `GlassPill`
- `TrackRow`
- `ArtworkTile`
- `MiniPlayer`
- `PlaybackControls`
- `SectionHeader`
- `ServiceStatusRow`
- `EmptyState` / `ErrorState` / `LoadingState`

Reutilizar componentes existentes quando adequados. Evitar duplicar componentes com nomes diferentes e a mesma função.

## 14. Critérios de aceitação visual

- Todas as telas principais seguem a paleta preto + âmbar.
- Spotify, YouTube Music, Biblioteca, Busca, Configurações e Editor não parecem telas de aplicativos diferentes.
- Mini-player e navegação não cobrem conteúdo.
- Glass é sutil e limitado aos elementos flutuantes.
- Nenhuma tela usa conteúdo fictício como se fosse dado real.
- Estados de erro, carregamento, vazio e desconectado estão desenhados.
- O app permanece fluido em aparelhos Android compatíveis, com fallback para efeitos caros.
- Comparar screenshots reais do app com as referências fornecidas; não considerar uma implementação concluída apenas por compilar.
