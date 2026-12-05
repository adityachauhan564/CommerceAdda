# Track 11 Specification: Phase 11 — CommerceAdda React Frontend

Build and refine **CommerceAdda** (`frontend/`, React 19 + TypeScript + Vite + Tailwind + shadcn/ui patterns + React Router + TanStack Query + Axios + RHF + Zod) through a 7-phase master redesign (`Phases A–G`):
- **Phase A:** Official light/dark palette tokens (`#F8FAFC`/`#FFFFFF`/`#4F46E5`/`#4338CA`/`#101828`/`#0891B2`/`#F59E0B`/`#172033`/`#64748B`/`#E2E8F0` and `#0B1220`/`#111B2E`/`#172338`/`#263449`/`#818CF8`/`#A3B2C7`), typography, reduced-motion CSS, local image assets (`frontend/public/images/`), resilient `ProductImage`, `Sheet`, `Breadcrumbs`, `PageHeader`, `MetricCard`.
- **Phase B:** Configurable dismissible Announcement Bar, 3-zone sticky header with live debounced search suggestions + mobile drawer (`Sheet`), 2-column Hero Showcase with product composition, compact Trust Benefit strip, Promotional Collection section, and comprehensive multi-column Footer.
- **Phase C:** Visual `CategoryCard`, refined `ProductCard` (grid + list variants, zero fabricated ratings/discounts), and reusable `CollectionPlaceholder`.
- **Phase D:** Product Discovery (`/products`) with breadcrumbs, grid/list toggle, `sellerId` + `inStockOnly` + price/brand/category filters, mobile Filter Sheet, and Product Detail (`/products/:slug`) with image gallery, fulfillment notes, stock-aware cart feedback, and Related Products.
- **Phase E:** Cart (`/cart`) with product thumbnails & multi-vendor grouping and Checkout (`/checkout`) with seller-wise sub-order clarity, idempotency protection, and authentic outcome handling.
- **Phase F:** Consistent Seller (`/seller/*`) & Admin/Ops (`/admin/*`) operational dashboards using shared `PageHeader`, `MetricCard`, and honest empty states.
- **Phase G:** Multi-viewport responsive polish (`375px`, `390px`, `768px`, `1024px`, `1440px`, `1920px`), accessibility audit, Vitest suite, `pnpm lint`/`test`/`build`, and Chrome DevTools console/image/overflow verification.
