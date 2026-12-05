# CommerceAdda Design Tokens & UI System

All frontend code (`frontend/`) MUST adhere to the typography, color, surface, spacing, and accessibility tokens defined below.

## 1. Typography

| Role | Font Family | CSS Variable / Tailwind | Weights | Usage |
| :--- | :--- | :--- | :--- | :--- |
| UI & Body | `Inter` | `--font-sans` / `font-sans` | `400`, `500`, `600`, `700` | Headings, navigation, product cards, tables, forms |
| Tabular & IDs | `JetBrains Mono` | `--font-mono` / `font-mono` | `400`, `500`, `600` | Order IDs, SKUs, correlation IDs, prices (`tabular-nums`) |

- **Base Scale:** `16px` (`1rem`) body text, `1.5` line height, `tabular-nums` on all prices, stock counts, and metrics.

## 2. Official Color Palette (Light & Dark Themes)

### Primary Light Theme (`:root`)
| Token | HSL | Hex | Usage |
| :--- | :--- | :--- | :--- |
| `--background` | `210 40% 98%` | `#F8FAFC` | Page background canvas |
| `--card` | `0 0% 100%` | `#FFFFFF` | Cards, drawers, modals surface |
| `--elevated` | `0 0% 100%` | `#FFFFFF` | Elevated popovers & dropdowns |
| `--navy` | `220 43% 11%` | `#101828` | Deep Navy brand contrast |
| `--foreground` | `221 38% 15%` | `#172033` | Main text |
| `--primary` | `243 75% 59%` | `#4F46E5` | Primary Indigo CTA, active nav, focus ring |
| `--primary-hover` | `245 58% 51%` | `#4338CA` | Primary hover state |
| `--accent` | `192 91% 36%` | `#0891B2` | Secondary cyan accent |
| `--promotion` | `38 92% 50%` | `#F59E0B` | Promotion / announcement highlight |
| `--muted-foreground` | `215 16% 47%` | `#64748B` | Secondary text, captions |
| `--subtle-foreground` | `215 20% 65%` | `#94A3B8` | Muted helper text |
| `--border` | `214 32% 91%` | `#E2E8F0` | Card, table, and input borders |
| `--success` | `142 71% 35%` | `#16A34A` | Confirmed orders, succeeded payments, in-stock |
| `--warning` | `38 92% 45%` | `#D97706` | Low stock, `PAYMENT_UNKNOWN`, pending approval |
| `--destructive` | `0 72% 51%` | `#DC2626` | Errors, cancellations, delete actions |

### Dark Theme (`.dark`)
| Token | HSL | Hex | Usage |
| :--- | :--- | :--- | :--- |
| `--background` | `220 49% 8%` | `#0B1220` | Page background canvas |
| `--card` | `219 46% 12%` | `#111B2E` | Card & drawer surface |
| `--elevated` | `218 42% 15%` | `#172338` | Elevated surface |
| `--border` | `216 32% 22%` | `#263449` | Borders |
| `--primary` | `234 89% 74%` | `#818CF8` | Primary CTA, active nav, focus ring |
| `--primary-hover` | `239 84% 67%` | `#6366F1` | Primary hover state |
| `--foreground` | `210 40% 98%` | `#F8FAFC` | Main text |
| `--muted-foreground` | `215 24% 71%` | `#A3B2C7` | Secondary text |

## 3. Spacing, Radius & Motion
- **Border Radius:** `--radius: 0.625rem` (`10px`) for cards/dialogs; `0.5rem` (`8px`) for inputs/buttons.
- **Focus Ring:** `2px` solid `--primary` with `2px` offset (`focus-visible:ring-2`).
- **Reduced Motion:** `@media (prefers-reduced-motion: reduce)` disables non-essential transitions and animations.
