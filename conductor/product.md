# Product Definition: CommerceAdda

**CommerceAdda** is a production-inspired, multi-vendor e-commerce marketplace engineered to demonstrate real-world distributed systems patterns in Java, Spring Boot, Kafka, PostgreSQL, Redis, React, Docker, and AWS.

## Target Personas
1. **Customer (`CUSTOMER`):** Discovers products across multiple sellers, manages cart and delivery addresses, completes idempotent multi-seller checkout (Parent Order + Seller Sub-Orders), and tracks live order/payment status.
2. **Seller (`SELLER`):** Applies for seller onboarding, manages product listings, attributes, images, inventory stock, and fulfills seller sub-orders with sales analytics.
3. **Admin (`ADMIN`):** Governs platform security, user roles, seller approvals, order/payment oversight, and platform health.
4. **Operations (`OPERATIONS`):** Monitors Saga/DLQ/payment reconciliation issues, handles operational interventions, and assists seller/order troubleshooting.
