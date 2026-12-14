# Revisão Visual e QA de Marca — Lume Player V3.1

**Referências aplicadas:** `design.md` + `docs/design-reference/01..06` + skills `lume-creative-direction` e `lume-compose-design-system`.

---

## 1. Diagnóstico da Captura Real (`06-current-output-problems-do-not-copy.jpg`) → Correções Aplicadas

Problemas observados na captura real da versão anterior e como foram eliminados na V3.1:
1. **Empilhamento excessivo de barras na aba YouTube Music:** havia um card Now Playing + uma pílula de Spectrum + o Mini-Player global + a Tab Bar (4 controles horizontais simultâneos).  
   → **Corrigido:** `YouTubeMusicScreen` agora usa o shell global do Lume sem duplicar mini-player nem pílula de espectro; o Spectrum global é sutil e configurável.
2. **Hero Fluted Glass cortado/sem hierarquia:** ao rolar ou abrir a aba, o topo do hero perdia a marca e o texto explicativo longo ocupava metade da tela.  
   → **Corrigido:** cabeçalho editorial consistente com Home/Biblioteca/Spotify + banner Fluted Glass compacto (`176 dp`) com ação clara *"Abrir YouTube Music"* e sem parede de texto.
3. **Inconsistência de paleta e tema claro quebrado:** telas misturavam `#000000`, `#070708`, `#0B0B0D` e `#F2A65A` hardcoded.  
   → **Corrigido:** todas as telas consomem `LocalLumeColors` com os tokens exatos de `design.md` (`LumeBlack #050506`, `LumeInk #0B0C0E`, `Graphite #151619`, `GraphiteRaised #202124`, `GlassTint #29231F`, `Amber #F3A35B`, `AmberBright #FFC078`, `Champagne #F5D8B4`) + paleta Warm-Paper Light dedicada.
4. **Placeholder genérico de capa ausente:** antes usava ícone `Icons.Rounded.MusicNote`.  
   → **Corrigido:** `LumeArtworkPlaceholder` usa o símbolo geométrico vetorial `LumeBrandMark`.

---

## 2. Sistema de Marca Vetorial Entregue

- `res/drawable/ic_lume_brand_mark.xml`: triângulo de play cristalino facetado + waveform âmbar simétrica de 5 barras em vetor escalável.
- `res/drawable/ic_lume_notification.xml`: silhueta monocromática limpa para notificações e camada `<monochrome>` do Adaptive Icon.
- `ui/components/LumeBrand.kt`: `LumeBrandMark`, `LumeWordmark` e `LumeArtworkPlaceholder`.
- `res/mipmap-anydpi-v26/ic_launcher*.xml` + `mipmap-*dpi`: ícone adaptativo com fundo `#050505`.

---

## 3. Transparência sobre Revisão Visual em Dispositivo Físico

- **O que foi verificado automaticamente:** compilação Kotlin/Compose sem erros, `testDebugUnitTest` e `lintDebug` no ambiente Linux remoto.
- **O que permanece pendente de validação manual em Android real:** captura de screenshots reais no aparelho/emulador (tela estreita, padrão, fonte ampliada 1.3×, Dark AMOLED e Warm-Paper Light), gestos de navegação Android 14–16 e comportamento visual do blur `Haze` + AGSL em hardware real. Nenhuma captura de conceito é apresentada como prova de execução em aparelho físico.
