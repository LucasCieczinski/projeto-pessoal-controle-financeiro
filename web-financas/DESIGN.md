# À Tona — Design System (`Warm Human`)

Direção estética unificada para o frontend **À Tona** (`web-financas`), combinando clareza editorial acolhedora para finanças pessoais sem ansiedade com precisão numérica e acessibilidade WCAG 2.1 AA / APCA em **Light Mode** e **Dark Mode**.

## 1. Arquétipo & Personalidade

- **Arquétipo:** `Warm Human` (editorial finance).
- **Light Mode:** Papel creme quente (`--bg`) com cartões em branco-marfim limpo (`--surface`), trilho lateral e títulos em ameixa-ardósia profundo (`--rail-bg` / `--fg`) e acento terracota vivo (`--accent`).
- **Dark Mode:** Fundo ameixa-carvão profundo (`--bg`), cartões elevados em ardósia acolhedora (`--surface`), tipografia creme quente (`--fg`) e terracota luminoso (`--accent`).
- **Zero-FOUC & Preferência:** `public/theme-init.js` lê `localStorage['atona.theme']` (ou `prefers-color-scheme`) antes da primeira pintura; `ThemeService` sincroniza `[data-theme]` e `<meta name="theme-color">`.

## 2. Tipografia

- **Display / Editorial (`--font-display`):** `'Fraunces Variable', 'Fraunces', Georgia, serif`
  - Uso: `h1`, títulos de seções editoriais, estados vazios humanizados, folio mensal e saldo principal.
- **UI & Dados (`--font-sans`):** `'Plus Jakarta Sans Variable', 'Plus Jakarta Sans', 'Segoe UI', Arial, sans-serif`
  - Uso: navegação, formulários, botões, rótulos, badges, tabelas e valores monetários.
- **Monospace (`--font-mono`):** `'JetBrains Mono', Consolas, 'Courier New', monospace`
- **Alinhamento Numérico:** Todos os valores monetários (`R$`) e percentuais devem aplicar `font-variant-numeric: tabular-nums`.

## 3. Paleta Semântica OKLCH

Todos os pares de texto/superfície atendem **WCAG 2.1 AA (`>= 4.5:1`)** e alvo **APCA (`|Lc| >= 60`)**.

| Token | Light (`:root`) | Dark (`[data-theme='dark']`) | Papel |
| :--- | :--- | :--- | :--- |
| `--bg` | `oklch(0.972 0.010 82)` | `oklch(0.160 0.018 280)` | Fundo base da página |
| `--surface` | `oklch(0.994 0.005 82)` | `oklch(0.205 0.020 280)` | Cartões, modais, tabelas |
| `--surface-muted` | `oklch(0.938 0.014 80)` | `oklch(0.255 0.022 280)` | Superfícies de destaque sutil / hover |
| `--rail-bg` | `oklch(0.230 0.032 280)` | `oklch(0.130 0.018 280)` | Sidebar, hero auth, faixa folio |
| `--rail-fg` | `oklch(0.955 0.008 82)` | `oklch(0.950 0.008 82)` | Texto primário sobre `--rail-bg` |
| `--rail-fg-muted` | `oklch(0.800 0.014 280)` | `oklch(0.790 0.015 280)` | Texto secundário sobre `--rail-bg` |
| `--fg` | `oklch(0.240 0.032 280)` | `oklch(0.940 0.010 82)` | Texto principal |
| `--fg-muted` | `oklch(0.450 0.022 280)` | `oklch(0.790 0.015 280)` | Rótulos, hints, placeholders |
| `--border` | `oklch(0.885 0.014 78)` | `oklch(0.310 0.020 280)` | Bordas estruturais |
| `--accent` | `oklch(0.510 0.145 32)` | `oklch(0.770 0.130 36)` | Ação e destaque terracota |
| `--accent-fg` | `oklch(0.990 0.005 82)` | `oklch(0.150 0.018 280)` | Texto sobre `--accent` |
| `--btn-primary-bg` | `oklch(0.230 0.032 280)` | `oklch(0.770 0.130 36)` | Botão primário de página |
| `--btn-primary-fg` | `oklch(0.990 0.005 82)` | `oklch(0.150 0.018 280)` | Texto sobre `--btn-primary-bg` |
| `--success-fg` / `--success-bg` | `oklch(0.390 0.105 162)` / `oklch(0.945 0.032 162)` | `oklch(0.770 0.120 162)` / `oklch(0.250 0.040 162)` | Entradas, saldo positivo, quitado |
| `--danger-fg` / `--danger-bg` | `oklch(0.420 0.145 28)` / `oklch(0.945 0.030 28)` | `oklch(0.800 0.130 30)` / `oklch(0.260 0.045 28)` | Saídas, atrasos, alertas |
| `--warning-fg` / `--warning-bg` | `oklch(0.430 0.115 72)` / `oklch(0.955 0.042 82)` | `oklch(0.820 0.120 75)` / `oklch(0.270 0.040 75)` | Avisos operacionais |
| `--info-fg` / `--info-bg` | `oklch(0.380 0.070 268)` / `oklch(0.935 0.022 268)` | `oklch(0.820 0.060 268)` / `oklch(0.270 0.032 268)` | Badges de ciclo / vencimento |
| `--chart-income` / `--chart-expense` | `oklch(0.540 0.125 162)` / `oklch(0.560 0.140 32)` | `oklch(0.720 0.125 162)` / `oklch(0.740 0.135 34)` | Séries de gráficos |

## 4. Ritmo, Raios, Foco e Movimento

- **Escala de espaços:** múltiplos de `4px` / `8px` (`8, 12, 16, 20, 24, 32, 48`).
- **Raios:** `--radius-sm: 6px`, `--radius-md: 10px`, `--radius-lg: 14px`.
- **Foco visível global:** `outline: 2px solid var(--focus-ring); outline-offset: 2px;` aplicado em `:where(button, a, input, select, textarea, summary, [tabindex]:not([tabindex='-1'])):focus-visible`, além de `:has(:focus-visible)` em wrappers compostos (`.money-input`, `.input`).
- **Movimento:** `--ease-out: cubic-bezier(0.16, 1, 0.3, 1)`, duração `<= 220ms`, respeitando `@media (prefers-reduced-motion: reduce)`.

## 5. Regras Anti-Slop

1. Proibido usar cores hexadecimais hardcoded para superfícies, texto ou bordas em novos estilos; usar sempre `var(--*)`.
2. Proibido aplicar gradientes radiais decorativos sem propósito funcional ou pseudo-elementos geométricos vazios em KPIs.
3. Proibido remover `outline` sem `:focus-visible` explícito ou usar anéis de baixo contraste.
4. Proibido reduzir contraste de texto/badges com `opacity` em blocos inteiros; diferenciar estados inativos/quitados por tokens semânticos de superfície e texto.
5. Quebras responsivas (`@media (max-width: ...)`) devem seguir ordem **estritamente decrescente** após as regras base desktop.
