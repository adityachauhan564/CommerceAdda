# 01 — Product Requirements, Functional/NFRs & RBAC

## 1. Product Requirements Document (PRD)

### Vision
**CommerceAdda** is a production-inspired, multi-vendor e-commerce marketplace designed to demonstrate real-world distributed systems engineering: microservices boundaries, event-driven architecture with Apache Kafka, Saga orchestration, transactional outbox, idempotency, inventory concurrency control, fault tolerance, observability, and AWS cloud deployment.

### Problem Statement
In a multi-vendor marketplace, a single customer checkout can span products from multiple independent sellers. Traditional monolithic transactions fail to scale or isolate faults across domains, while naive microservices introduce dual-write bugs, overselling under concurrent load, duplicate payment charges on retries, and silent message loss. **CommerceAdda** solves these problems with explicit bounded contexts, database-per-service ownership, orchestrated Sagas, and atomic inventory reservations.

### Core Product Scope (MVP)
- **Multi-Seller Catalog:** Approved sellers publish and manage products, categories, images, and attributes.
- **Persistent Cart & Multi-Seller Checkout:** Customers browse, maintain an active cart, and check out in one payment using a **Parent Order + Seller Sub-Orders** model.
- **Atomic Inventory Reservations:** Prevents overselling under concurrent checkout traffic and automatically releases expired or compensated reservations.
- **Orchestrated Order & Payment Saga:** Coordinates inventory reservation, payment execution (simulated provider with failure/timeout modes), confirmation, and compensation.
- **Independent Notifications:** Email and in-app notifications consumed asynchronously via Kafka without ever blocking or cancelling a successful order.
- **Role-Based Portals:** Dedicated Customer Storefront, Seller Dashboard, and Admin/Operations Console.

### Explicit Non-Goals (Future Modules)
- **Shipping & Carrier Integration** (documented as a future module).
- **Promotions, Coupons & Loyalty Engine** (documented as a future module).
- **Real PCI-DSS Card Vaulting** (simulated payment provider adapter used; zero raw card/CVV storage).

---

## 2. Functional and Non-Functional Requirements

### Functional Requirements (FR)

| ID | Domain | Requirement |
| :--- | :--- | :--- |
| **FR-01** | Identity | Customers can register, log in, log out, refresh tokens, manage profile, and manage shipping addresses. |
| **FR-02** | Identity | Sellers can apply for onboarding (`PENDING_APPROVAL`) and must be approved (`APPROVED`) by `ADMIN` or `OPERATIONS` before publishing products. |
| **FR-03** | Catalog | Approved sellers can create, update, activate, and deactivate their own products, images, attributes, and category mappings. |
| **FR-04** | Catalog | Public users can browse, paginate, sort, filter, and search active products. |
| **FR-05** | Cart | Authenticated customers can maintain an active cart, add/update/remove items, clear cart, and validate product availability. |
| **FR-06** | Inventory | Inventory tracks `available` and `reserved` stock per SKU, enforces non-negative stock, supports idempotent reserve/confirm/release, expires stale reservations, and records stock movements. |
| **FR-07** | Order | Customers can submit an idempotent checkout request creating a Parent Order + Seller Sub-Orders with immutable product and address snapshots. |
| **FR-08** | Order | An orchestrated Saga drives the order through inventory reservation, payment initiation, confirmation, or compensating inventory release. |
| **FR-09** | Payment | Payment service supports idempotent payment creation, state transitions (`CREATED`, `PROCESSING`, `SUCCEEDED`, `FAILED`, `UNKNOWN`, `REFUNDED`), webhook signature verification, and reconciliation. |
| **FR-10** | Notification | Notification service consumes Kafka domain events idempotently to deliver in-app and email notifications and maintain user notification preferences/history. |
| **FR-11** | Admin/Ops | `ADMIN` and `OPERATIONS` can manage users/roles, approve/suspend sellers, monitor orders/payments, inspect DLQs, and view system metrics. |

### Non-Functional Requirements (NFR)

| ID | Category | Requirement |
| :--- | :--- | :--- |
| **NFR-01** | Consistency | Zero negative inventory under concurrent requests; zero dual-write loss between DB commits and Kafka events (via Transactional Outbox). |
| **NFR-02** | Idempotency | Client retries (`Idempotency-Key`) and duplicate Kafka deliveries (`processed_events`) must never create duplicate orders, reservations, or charges. |
| **NFR-03** | Fault Tolerance | Downstream timeouts or transient errors must be bounded by Resilience4j (timeouts, circuit breakers, retries); `UNKNOWN` payment outcomes must trigger reconciliation rather than blind cancellation. |
| **NFR-04** | Decoupling | Notification provider failures must never roll back or cancel an already-paid order. |
| **NFR-05** | Security | Passwords hashed with BCrypt; refresh tokens stored only as SHA-256 hashes; strict RBAC and IDOR ownership checks on every resource. |
| **NFR-06** | Observability | Every HTTP request and Kafka event carries `X-Correlation-Id` and OpenTelemetry `traceId`; metrics exposed to Prometheus/Grafana. |
| **NFR-07** | Maintainability | Independently buildable Java 21 / Spring Boot 3.4.x services with Flyway migrations and Testcontainers integration tests. |

---

## 3. User Roles and Permissions

**CommerceAdda** defines four user roles plus an internal `SYSTEM` principal:

| Capability | `CUSTOMER` | `SELLER` | `OPERATIONS` | `ADMIN` | `SYSTEM` |
| :--- | :---: | :---: | :---: | :---: | :---: |
| Browse/Search Active Catalog | Yes | Yes | Yes | Yes | Yes |
| Manage Own Profile & Addresses | Yes | Yes | Yes | Yes | — |
| Manage Own Cart & Checkout | Yes | — | — | — | — |
| View/Cancel Own Orders | Yes | — | — | — | — |
| Apply for Seller Onboarding | Yes | — | — | — | — |
| CRUD Own Products & Inventory | — | Yes (Approved) | — | — | — |
| View/Fulfill Own Seller Sub-Orders | — | Yes (Approved) | — | — | — |
| Approve / Suspend Sellers | — | — | Yes | Yes | — |
| Monitor Orders, Payments & DLQs | — | — | Yes | Yes | — |
| Manage User Roles & System Config | — | — | — | Yes | — |
| Internal Saga / Webhook / Reconciliation | — | — | — | — | Yes |
