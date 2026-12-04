# 02 — System Context, Container & Microservices Diagrams

## 1. System Context Diagram (C4 Level 1)

```mermaid
flowchart TB
    Customer["Customer<br/>(Browser / Mobile Web)"]
    Seller["Seller<br/>(Merchant Portal)"]
    AdminOps["Admin & Operations<br/>(Platform Governance)"]

    CommerceAdda["CommerceAdda Platform<br/>Multi-Vendor E-Commerce Marketplace"]

    PayProvider["External / Simulated Payment Provider<br/>(Card / UPI / Webhook Callbacks)"]
    EmailProvider["Email / SMTP Provider<br/>(MailHog in Dev / SES in Prod)"]

    Customer -->|"Browse, Cart, Checkout, Track Orders"| CommerceAdda
    Seller -->|"Manage Products, Stock, Sub-Orders"| CommerceAdda
    AdminOps -->|"Approve Sellers, Monitor Sagas, Audit"| CommerceAdda
    CommerceAdda -->|"Charge, Refund, Reconcile"| PayProvider
    PayProvider -->|"Signed Webhook Callbacks"| CommerceAdda
    CommerceAdda -->|"Transactional Emails"| EmailProvider
```

---

## 2. Container Architecture Diagram (C4 Level 2)

```mermaid
flowchart TB
    User["Customer / Seller / Admin Browser"] -->|"HTTPS"| SPA["frontend/<br/>React + TypeScript + Vite"]
    SPA -->|"REST + JSON + Cookies<br/>/api/v1/**"| GW["api-gateway<br/>Spring Cloud Gateway"]

    GW -->|"Rate Limit"| Redis[("Redis 7<br/>Rate Limits / Cache")]

    GW --> ID["identity-service"]
    GW --> CAT["catalog-service"]
    GW --> CART["cart-service"]
    GW --> INV["inventory-service"]
    GW --> ORD["order-service"]
    GW --> PAY["payment-service"]
    GW --> NOTIF["notification-service"]

    ID --> DB_ID[("PostgreSQL<br/>identity_db")]
    CAT --> DB_CAT[("PostgreSQL<br/>catalog_db")]
    CAT --> Redis
    CART --> DB_CART[("PostgreSQL<br/>cart_db")]
    CART --> Redis
    INV --> DB_INV[("PostgreSQL<br/>inventory_db")]
    ORD --> DB_ORD[("PostgreSQL<br/>order_db")]
    PAY --> DB_PAY[("PostgreSQL<br/>payment_db")]
    NOTIF --> DB_NOTIF[("PostgreSQL<br/>notification_db")]

    ORD <-->|"Outbox + Events"| Kafka(("Apache Kafka<br/>KRaft Mode"))
    INV <-->|"Events"| Kafka
    PAY <-->|"Events"| Kafka
    Kafka -->|"Events"| NOTIF

    subgraph Monitoring["Observability Stack"]
        Prom["Prometheus"]
        Graf["Grafana"]
        OTel["OpenTelemetry Collector"]
        Prom --> Graf
    end
```

---

## 3. Microservices Architecture Diagram

```mermaid
flowchart LR
    GW["api-gateway"] -->|"/api/v1/auth/**, /users/**, /sellers/**, /admin/users/**"| ID["identity-service"]
    GW -->|"/api/v1/products/**, /categories/**"| CAT["catalog-service"]
    GW -->|"/api/v1/cart/**"| CART["cart-service"]
    GW -->|"/api/v1/inventory/**"| INV["inventory-service"]
    GW -->|"/api/v1/orders/**"| ORD["order-service<br/>(Saga Orchestrator)"]
    GW -->|"/api/v1/payments/**, /webhooks/payments"| PAY["payment-service"]
    GW -->|"/api/v1/notifications/**"| NOTIF["notification-service"]

    CART -.->|"Sync REST: validate product/price"| CAT
    CART -.->|"Sync REST: check availability"| INV
    ORD -.->|"Sync REST: snapshot product/seller"| CAT

    ORD -->|"Kafka: order.created, inventory.release.requested, payment.initiated"| Kafka(("Kafka KRaft"))
    Kafka -->|"inventory.reserved / rejected"| ORD
    Kafka -->|"payment.succeeded / failed"| ORD
    Kafka -->|"order.confirmed / cancelled / notification.requested"| NOTIF

    subgraph Future["Future Extension Modules (Not Implemented in MVP)"]
        SHIP["shipping-service<br/>(Consumes order.confirmed)"]
        PROMO["promotions-service<br/>(Validates coupons at checkout)"]
    end
    Kafka -.->|"Future"| SHIP
    ORD -.->|"Future"| PROMO
```
