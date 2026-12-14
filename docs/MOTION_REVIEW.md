# Lume Player — Revisão de Motion & Adaptive Liquid Glass (v3.2.0)

## Motion Tokens (`LumeMotion` em `LumeTheme.kt`)
- **`QUICK_MS = 120`**: respostas táteis curtas, chips, ícones e estados selecionados.
- **`FAST_MS = 140`**: microinterações de botão e feedback imediato.
- **`STANDARD_MS = 200`**: transições de estado de barra, abas e painéis secundários.
- **`EMPHASIZED_MS = 280`** (`CubicBezierEasing(0.2f, 0f, 0f, 1f)`): abertura/fechamento de Now Playing e overlays principais.
- **`springSpec`** (`dampingRatio = 0.84f`, `stiffness = 420f`): física contida sem bounce exagerado.
- **Redução de movimento**: todos os helpers (`quickSpec`, `standardSpec`, `emphasizedSpec`, `springSpec`) degradam automaticamente para `snap()` quando `LocalReducedMotion.current == true` (configuração do sistema ou toggle "Animações da interface").

## Adaptive Liquid Glass (`GlassQuality` + `LocalGlassQuality`)
Configurável em **Configurações > Aparência e personalização > Qualidade do Liquid Glass** (persistido em `LumeSettings.glassQuality`, padrão `AUTO`):

| Perfil | Comportamento em `liquidGlass()` | `FlutedGlass` / `DynamicMesh` | Quando o `AUTO` escolhe |
|---|---|---|---|
| **FULL** | Blur real-time Haze + shader especular AGSL (API 33+) | Blur + AGSL / drift suave tocando | API 33+ e `memoryClass >= 256 MB` |
| **BALANCED** | Blur Haze reduzido (65%), sem ruído e sem AGSL | Blur leve sem AGSL / orbes estáticos | API 31–32 ou memória intermediária |
| **LITE** | Gradiente translúcido sólido de alto contraste + hairline | Sem blur, gradiente base estático | `isLowRamDevice`, `memoryClass < 192 MB`, API < 31 ou Redução de Movimento |

## Regras de disciplina visual preservadas
- Liquid Glass restrito a **chrome flutuante** (tab bar flutuante, mini-player, toast) — **nunca** aplicado em linhas de `LazyColumn`.
- Identidade Lume preservada: AMOLED `#050506`, grafite `#151619`, âmbar `#F3A35B`, champagne `#F5D8B4`.
- Zero `Brush` ou `RuntimeShader` alocado por frame em `DynamicMeshBackground`, `FlutedGlass` e `LiquidGlass`.
- Zero `Path` alocado por frame em `LumeSpectrum`.
