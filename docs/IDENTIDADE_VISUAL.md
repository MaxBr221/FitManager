# FitManager | Identidade Visual (`UX-01`)

Guia enxuto para manter consistência visual em toda a interface web do FitManager usando **Tailwind CSS v4** (`@theme` em [frontend/src/index.css](../frontend/src/index.css)), sem bibliotecas pesadas ou fontes externas.

## 1. Princípios

- **Simples e funcional:** superfícies claras (`slate-50`/`white`), foco no treino e leitura rápida no celular.
- **Saúde e energia com contraste acessível:** destaque **Emerald** (`#047857`) com contraste **WCAG AA ≥ `4.5:1`** para texto e ações principais.
- **Mobile-first:** controles interativos principais com altura mínima de `44px` (`min-h-11`) e inputs com `text-base sm:text-sm` (evita zoom automático no iOS).

## 2. Tokens semânticos (`@theme`)

| Token | Valor | Uso | Contraste / Observação |
| :--- | :--- | :--- | :--- |
| `--color-brand` | `#047857` (`emerald-700`) | Botões primários, item ativo da nav, anéis de foco | `5.48:1` com branco (WCAG AA ✅) |
| `--color-brand-hover` | `#065f46` (`emerald-800`) | Hover primário e texto de badges `brand` | `7.68:1` com branco (WCAG AAA ✅) |
| `--color-brand-soft` | `#ecfdf5` (`emerald-50`) | Fundo de badges e destaques leves | Usar com `--color-brand-hover` (`7.29:1`) |
| `--color-brand-accent` | `#059669` (`emerald-600`) | Elementos não-textuais (ícones/traços de gráfico) | ≥ `3:1` em componentes gráficos (`3.77:1`) |
| `--color-canvas` | `#f8fafc` (`slate-50`) | Fundo global da aplicação | — |
| `--color-surface` | `#ffffff` | Cards, barras de navegação, campos de formulário | — |
| `--color-surface-subtle` | `#f1f5f9` (`slate-100`) | Hover neutro, campos desabilitados, badge `neutral` | — |
| `--color-border-default` | `#e2e8f0` (`slate-200`) | Bordas de cards e divisórias | — |
| `--color-border-strong` | `#cbd5e1` (`slate-300`) | Bordas de botões secundários e divisórias | Controles de formulário usam `--color-ink-subtle` (`4.76:1`, WCAG 1.4.11) |
| `--color-ink` | `#0f172a` (`slate-900`) | Títulos, rótulos e texto principal | `17.85:1` sobre branco |
| `--color-ink-muted` | `#475569` (`slate-600`) | Descrições e texto secundário | `7.58:1` sobre branco |
| `--color-ink-subtle` | `#64748b` (`slate-500`) | Metadados discretos e itens inativos da nav | `4.76:1` sobre branco; `4.55:1` sobre `canvas` (evitar sobre `surface-subtle`, onde cai para `4.34:1`) |
| `--color-success-{bg,border,text}` / `--color-warning-{bg,border,text}` / `--color-danger` (`-hover`, `-bg`, `-border`, `-text`) | `emerald-800` / `amber-800` / `red-700` | Alertas, erros e estados de domínio | Sempre acompanhados de texto claro (nunca só cor) |

## 3. Tipografia e elevação

- **Fonte:** pilha nativa do sistema (`ui-sans-serif, system-ui, ...`) — carregamento instantâneo e sem dependência externa.
- **Raios padrão:** `0.5rem` (`rounded-lg`) para controles/inputs/botões e `1rem` (`rounded-2xl`) para cards principais.
- **Elevação:** `shadow-sm` leve sobre borda `border-border-default`.

## 4. Marca e componentes reutilizáveis

- **`frontend/public/favicon.svg` + `BrandLogo` (`frontend/src/components/BrandLogo.tsx`):** ícone geométrico de halter em `#047857` (`aria-hidden="true"`). Use `showWordmark` apenas quando não houver um `<h1>` `"FitManager"` adjacente.
- **`Button` e `buttonClasses` (`frontend/src/components/ui/Button.tsx`):** variantes `primary`, `secondary`, `ghost` e `danger`; `type="button"` por padrão. Use `buttonClasses(...)` em elementos `<Link>` para evitar aninhamento inválido de controles.
- **`Badge` (`frontend/src/components/ui/Badge.tsx`):** variantes `neutral`, `brand`, `success`, `warning` e `danger`.

## 5. Evolução

As próximas entregas de UX (`UX-02` layouts por perfil, `UX-03` navegação, `UX-04` formulários, `UX-05` estados, `UX-06` responsividade, `UX-07` acessibilidade) devem reutilizar os tokens `@theme` e primitives criados aqui.
