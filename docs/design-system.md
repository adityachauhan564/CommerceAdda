# CommerceAdda — UI/UX Design System

> **Scope:** Design system specification for `frontend/` (**React + TypeScript + Vite + Tailwind CSS + shadcn/ui + Lucide icons + TanStack Query**). Tokens are locked in [design-tokens.md](../conductor/design-tokens.md). This document defines visual standards and reusable patterns only—no fake backend integrations are assumed.

---

## 1. Brand Identity & Multi-Experience Architecture

**CommerceAdda** serves three distinct user experiences from a unified component library while tailoring navigation density and layout to each persona:

| Experience | Target Roles | Layout Shell | Visual Density |
| :--- | :--- | :--- | :--- |
| **Customer Storefront** | Public / `CUSTOMER` | Top sticky navbar + mega-search + category bar + responsive grid + footer | Editorial & spacious (`max-w-7xl`) |
| **Seller Dashboard** | `SELLER` (Approved) | Collapsible left sidebar (`240px`) + top workspace bar + KPI/table canvas | Medium-high operational density |
| **Admin & Ops Console** | `ADMIN`, `OPERATIONS` | Fixed left sidebar (`260px`) + environment/health badge + dense data grids | High analytical & monitoring density |

---

## 2. Typography, Themes & Accessibility

- **Fonts:** `Inter` (`--font-sans`) for UI/copy; `JetBrains Mono` (`--font-mono`) with `tabular-nums` for prices, SKUs, order IDs, and correlation IDs.
- **Light & Dark Themes:** Class-based `.dark` toggle persisted in `localStorage`, defaulting to `prefers-color-scheme`. All surface/text pairings meet **WCAG 2.1 AA** (`>= 4.5:1` normal text, `>= 3:1` large text/UI controls).
- **Keyboard & Screen Readers:** Full tab-order support, visible `focus-visible` rings, `aria-label` on icon-only buttons, and `aria-live="polite"` on toast/cart updates.

---

## 3. Responsive Breakpoints & Grid Rules

| Breakpoint | Width | Storefront Grid | Dashboard Layout |
| :--- | :--- | :--- | :--- |
| Mobile (`< sm`) | `< 640px` | 1–2 product columns, bottom/drawer nav | Slide-over sheet sidebar, stacked KPI cards |
| Tablet (`md`) | `768px+` | 2–3 product columns, collapsible filter drawer | Icon-rail or drawer sidebar, 2-col KPIs |
| Desktop (`lg`/`xl`) | `1024px+` | 4 product columns, persistent left filter rail | Full sidebar + 4-col KPI row + split charts |

---

## 4. Reusable Component Standards (`shadcn/ui` + Tailwind)

### Data Display & Navigation
- **Product Card:** 4:3 image container (skeleton placeholder), seller badge, title (2-line clamp), price (`tabular-nums`), stock status pill (`In Stock`, `Low Stock`, `Out of Stock`), quick-add CTA.
- **Data Table (`@tanstack/react-table` pattern):** Sticky header, sortable columns, server-side pagination bar (`page`, `size`, `totalElements`), row selection where applicable, and horizontal scroll wrapper on mobile.
- **Filter Toolbar:** Debounced search input (`300ms`), multi-select category/status facets, price range, and active-filter chips with "Clear all".
- **KPI & Analytics Cards:** Title, primary metric (`tabular-nums`), delta badge, and lightweight SVG/Recharts responsive container with accessible tooltips.

### Feedback, Overlays & Forms
- **Forms:** `React Hook Form` + `Zod` resolver, inline field-level errors (`aria-invalid`), disabled submit state with spinner during TanStack Query mutations.
- **Dialogs & Drawers:** `shadcn/ui` `Dialog` for forms/details; `Sheet` for mobile filters and cart preview.
- **Confirmation Dialog (`AlertDialog`):** Mandatory before destructive or irreversible actions (order cancellation, product deactivation, seller suspension, address deletion).
- **Toast Notifications:** Non-blocking top-right/bottom-right toasts (`Success`, `Error`, `Warning`, `Info`) with auto-dismiss and manual close.

### Async UI States (Mandatory on Every View)
1. **Skeleton Loading States:** Layout-matched `Skeleton` blocks (cards, table rows, detail headers) preventing Cumulative Layout Shift (CLS).
2. **Empty States:** Clear icon (Lucide), concise explanation, and primary recovery CTA (e.g., *"Your cart is empty — Browse products"*).
3. **Error States:** Inline `Alert` card displaying RFC 7807 `ProblemDetail` message, `correlationId` (for support/debugging), and a **Retry** button wired to TanStack Query `refetch()`.
