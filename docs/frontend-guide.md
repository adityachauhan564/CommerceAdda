# CommerceAdda — React Frontend Guide (`Phase 11`)

The **CommerceAdda** frontend (`frontend/`) is built with **React 19, TypeScript, Vite, Tailwind CSS, shadcn/ui-pattern components, React Router, TanStack Query, Axios, React Hook Form, and Zod**, adhering to [design-tokens.md](../conductor/design-tokens.md), [design-system.md](./design-system.md), and [routes-and-pages.md](./routes-and-pages.md).

---

## 1. Portals & Implemented Routes

| Experience | Routes | Guard Roles |
| :--- | :--- | :--- |
| **Storefront & Auth** | `/`, `/products`, `/products/:slug`, `/login`, `/register` | Public |
| **Customer Account** | `/cart`, `/checkout`, `/orders`, `/orders/:id/tracking`, `/addresses`, `/profile`, `/notifications` | `CUSTOMER` / Authenticated |
| **Seller Dashboard** | `/seller/dashboard`, `/seller/products`, `/seller/inventory`, `/seller/orders`, `/seller/analytics` | `SELLER` |
| **Admin & Ops Console** | `/admin/dashboard`, `/admin/users`, `/admin/sellers`, `/admin/products`, `/admin/orders`, `/admin/payments`, `/admin/monitoring` | `ADMIN`, `OPERATIONS` |

---

## 2. Design System & Architecture Highlights

- **Official Light & Dark Design Tokens ([index.css](../frontend/src/index.css), [tailwind.config.ts](../frontend/tailwind.config.ts)):** Light theme defaults (`#4F46E5` primary, `#101828` navy, `#F8FAFC` page background, `#FFFFFF` surface, `#0891B2` cyan accent, `#F59E0B` promotion amber, `#172033` main ink) and complete Dark theme (`#0B1220` background, `#111B2E` surface, `#172338` elevated surface, `#818CF8` primary, `#F8FAFC` main ink). Class-based `.dark` mode is persisted in `localStorage` (`commerceadda_theme`).
- **Storefront & Discovery Components ([components/storefront/](../frontend/src/components/storefront), [components/common/](../frontend/src/components/common)):** Dismissible `AnnouncementBar`, 3-zone sticky `StorefrontLayout` with debounced live search suggestions and mobile `Sheet` drawer, two-column `HeroShowcase`, `TrustBenefitStrip`, visual `CategoryCard` grid, `ProductCard` (grid and list variants), `PromotionalCollectionBanner`, `CollectionPlaceholder`, and multi-column `StorefrontFooter`. Product discovery (`/products`) supports breadcrumbs, URL-synced category/price/brand/seller/in-stock filters, mobile filter drawer, explicit sort orders (`price,asc`, `price,desc`), and grid/list views.
- **Unified Seller & Admin Consoles ([PortalSidebarLayout.tsx](../frontend/src/components/layout/PortalSidebarLayout.tsx)):** Operational sidebar layout paired with `PageHeader`, `MetricCard`, responsive `TableWrapper` views, and honest empty states for unavailable backend metrics or seller sub-orders.
- **Offline Development Preview Isolation ([media.ts](../frontend/src/lib/media.ts), [devSeedData.ts](../frontend/src/lib/devSeedData.ts)):** Studio product assets under `frontend/public/images/` map cleanly to catalog seed URLs, while offline preview data renders only when `import.meta.env.DEV` is true and backend APIs fail with network/connectivity errors.
- **Single-Flight Refresh Axios Client ([apiClient.ts](../frontend/src/lib/apiClient.ts)):** Injects `X-Correlation-Id` and Bearer access tokens on every call, deduplicates concurrent `401` refreshes via `POST /api/v1/auth/refresh` (`commerceadda_refresh` HttpOnly cookie), and converts backend errors into typed RFC 7807 `ApiError` instances (`correlationId`, `detail`, `errors`).
- **Idempotent Checkout ([CheckoutPage.tsx](../frontend/src/pages/customer/CheckoutPage.tsx)):** Displays seller-wise sub-order breakdowns and generates a per-attempt `Idempotency-Key` UUID preserved across retries.
- **Accessibility & Motion:** Keyboard skip links (`Skip to main content` / `Skip to portal content`), semantic landmarks, visible `focus-visible` rings, `aria-live="polite"` toasts, `Inter` + `JetBrains Mono` (`tabular-nums`), and `@media (prefers-reduced-motion: reduce)` guards.

---

## 3. Commands

```bash
pnpm --dir frontend install
pnpm --dir frontend lint
pnpm --dir frontend test
pnpm --dir frontend build
pnpm --dir frontend dev
```
