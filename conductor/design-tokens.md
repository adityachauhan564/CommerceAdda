# CommerceAdda Design Tokens & UI System

All frontend code (`frontend/`) MUST adhere to the typography, color, surface, spacing, and accessibility tokens defined below.

## 1. Typography

| Role | Font Family | CSS Variable / Tailwind | Weights | Usage |
| :--- | :--- | :--- | :--- | :--- |
| UI & Body | `Inter` | `--font-sans` / `font-sans` | `400`, `500`, `600`, `700` | Headings, navigation, product cards, tables, forms |
| Tabular & IDs | `JetBrains Mono` | `--font-mono` / `font-mono` | `400`, `500`, `600` | Order IDs, SKUs, correlation IDs, prices (`tabular-nums`) |

- **Base Scale:** `16px` (`1rem`) body text, `1.5` line height, `tabular-nums` on all prices, stock counts, and metrics.

## 2. Color Palette (Light & Dark Themes)

CommerceAdda pairs an **Indigo-Violet Marketplace Accent** with high-contrast neutral slate surfaces and crisp semantic status colors (WCAG 2.1 AA >= 4.5:1 contrast for text).

### Light Theme (`:root`)
| Token | HSL | Hex | Usage |
| :--- | :--- | :--- | :--- |
| `--background` | `210 40% 98%` | `#F8FAFC` | App canvas |
| `--foreground` | `222 47% 11%` | `#0F172A` | Primary text |
| `--card` | `0 0% 100%` | `#FFFFFF` | Cards, drawers, modals |
| `--primary` | `243 75% 59%` | `#4F46E5` | Primary CTA, active nav, focus ring |
| `--primary-foreground` | `0 0% 100%` | `#FFFFFF` | Text on primary |
| `--secondary` | `210 40% 94%` | `#EBF1F8` | Secondary buttons & pills |
| `--muted` | `210 40% 94%` | `#EBF1F8` | Skeletons & subtle containers |
| `--muted-foreground` | `215 16% 42%` | `#5A687D` | Captions, metadata |
| `--border` | `214 32% 88%` | `#D7E0EC` | Card, table, and input borders |
| `--destructive` | `0 84% 60%` | `#EF4444` | Errors, cancellations, delete actions |
| `--success` | `142 71% 35%` | `#16A34A` | Confirmed orders, succeeded payments |
| `--warning` | `38 92% 45%` | `#D97706` | Low stock, `PAYMENT_UNKNOWN`, pending approval |

### Dark Theme (`.dark`)
| Token | HSL | Hex | Usage |
| :--- | :--- | :--- | :--- |
| `--background` | `222 47% 7%` | `#090F1C` | App canvas |
| `--foreground` | `210 40% 98%` | `#F8FAFC` | Primary text |
| `--card` | `222 47% 10%` | `#0E1729` | Cards, drawers, modals |
| `--primary` | `239 84% 67%` | `#6366F1` | Primary CTA, active nav, focus ring |
| `--primary-foreground` | `0 0% 100%` | `#FFFFFF` | Text on primary |
| `--secondary` | `217 33% 16%` | `#1B263B` | Secondary buttons & pills |
| `--muted` | `217 33% 16%` | `#1B263B` | Skeletons & subtle containers |
| `--muted-foreground` | `215 20% 68%` | `#9CAAB9` | Captions, metadata |
| `--border` | `217 33% 20%` | `#22304A` | Borders |

## 3. Spacing, Radius & Elevation
- **Spacing Scale:** `4px` base unit (`4`, `8`, `12`, `16`, `24`, `32`, `48`, `64`).
- **Border Radius:** `--radius: 0.625rem` (`10px`) for cards/dialogs; `0.5rem` (`8px`) for inputs/buttons; `9999px` for status pills.
- **Focus Ring:** `2px` solid `--primary` with `2px` offset (`focus-visible:ring-2`).
