# CommerceAdda — Routes, Pages & Portal Architecture

> **Note:** Routes below define the planned `frontend/` React Router structure and the future backend API endpoints they will consume once Phases 4–10 are implemented. No fake backend integrations are created in Phase 2.

---

## 1. Customer Storefront Routes (`/` — Public & `CUSTOMER`)

| Route | Page | Auth Guard | Key UI Modules & Future API |
| :--- | :--- | :--- | :--- |
| `/` | **Homepage** | Public | Hero banner, featured categories, trending products grid, seller CTA (`GET /api/v1/products`, `/categories`) |
| `/products` | **Product Listing** | Public | Left filter rail (category, price, seller), sort dropdown, debounced search, paginated grid |
| `/products/:slug` | **Product Detail** | Public | Image gallery, seller info, attributes table, live stock badge, quantity stepper, Add to Cart |
| `/cart` | **Cart** | `CUSTOMER` | Line items grouped by seller, quantity controls, availability warnings, subtotal, Proceed to Checkout |
| `/checkout` | **Checkout** | `CUSTOMER` | Saved address selector, order summary (Parent + Seller Sub-Orders preview), auto-generated `Idempotency-Key`, Place Order CTA |
| `/orders` | **Order History** | `CUSTOMER` | Paginated order list with status pills (`PENDING`, `CONFIRMED`, `CANCELLED`, `PAYMENT_UNKNOWN`) |
| `/orders/:id/tracking` | **Order Tracking** | `CUSTOMER` | Live Saga & fulfillment timeline, per-seller sub-order breakdown, cancel order confirmation dialog |
| `/profile` | **Profile** | Authenticated | User details form, password/session actions, seller onboarding status |
| `/addresses` | **Addresses** | `CUSTOMER` | Address cards grid, default shipping toggle, add/edit modal, delete confirmation dialog |

---

## 2. Seller Dashboard Routes (`/seller/*` — `SELLER`)

| Route | Page | Auth Guard | Key UI Modules & Future API |
| :--- | :--- | :--- | :--- |
| `/seller/dashboard` | **Seller Dashboard** | `SELLER` | KPI cards (revenue, pending sub-orders, low-stock SKUs), recent sub-orders table |
| `/seller/products` | **Seller Products** | `SELLER` | Product data table, create/edit product form dialog, image/attribute editor, activate/deactivate toggle |
| `/seller/inventory` | **Seller Inventory** | `SELLER` | SKU stock table (`available`, `reserved`), stock adjustment modal, movement history drawer |
| `/seller/orders` | **Seller Orders** | `SELLER` | Seller Sub-Order list, status filters, order detail & fulfillment status update |
| `/seller/analytics` | **Seller Analytics** | `SELLER` | Revenue & order volume charts, top-performing SKUs, date-range filter |

---

## 3. Admin & Operations Routes (`/admin/*` — `ADMIN`, `OPERATIONS`)

| Route | Page | Auth Guard | Key UI Modules & Future API |
| :--- | :--- | :--- | :--- |
| `/admin/dashboard` | **Admin Dashboard** | `ADMIN`, `OPERATIONS` | Platform GMV, active sellers, order Saga health summary, recent alerts |
| `/admin/users` | **User Management** | `ADMIN` | User table, search/role filter, role assignment dialog (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`) |
| `/admin/sellers` | **Seller Management** | `ADMIN`, `OPERATIONS` | Seller onboarding queue (`PENDING_APPROVAL`), approve/reject/suspend confirmation dialogs |
| `/admin/products` | **Product Oversight** | `ADMIN`, `OPERATIONS` | Cross-seller catalog table, moderation/deactivation controls |
| `/admin/orders` | **Order Monitoring** | `ADMIN`, `OPERATIONS` | All Parent Orders & Sub-Orders, Saga state filter (`PAYMENT_UNKNOWN`, `COMPENSATING`), correlation ID inspection |
| `/admin/payments` | **Payment Monitoring** | `ADMIN`, `OPERATIONS` | Payment attempts, `UNKNOWN`/failed payments, webhook log, manual reconciliation trigger |
| `/admin/monitoring` | **System Monitoring** | `ADMIN`, `OPERATIONS` | Service Actuator health status, Kafka DLQ inspection/replay, audit log viewer, Grafana/Prometheus quick links |
