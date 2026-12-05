# CommerceAdda — Architecture & Technical Documentation

Welcome to the **CommerceAdda** architecture and engineering documentation hub. All 18 Phase 1 deliverables are organized below.

## Phase 1 Deliverables Index

| # | Deliverable | Document |
| :-: | :--- | :--- |
| 1 | Product Requirements Document (PRD) | [01-prd-and-requirements.md](./01-prd-and-requirements.md#1-product-requirements-document-prd) |
| 2 | Functional & Non-Functional Requirements | [01-prd-and-requirements.md](./01-prd-and-requirements.md#2-functional-and-non-functional-requirements) |
| 3 | User Roles & Permissions | [01-prd-and-requirements.md](./01-prd-and-requirements.md#3-user-roles-and-permissions) |
| 4 | System Context Diagram | [02-architecture-diagrams.md](./02-architecture-diagrams.md#1-system-context-diagram-c4-level-1) |
| 5 | Container Architecture Diagram | [02-architecture-diagrams.md](./02-architecture-diagrams.md#2-container-architecture-diagram-c4-level-2) |
| 6 | Microservices Architecture Diagram | [02-architecture-diagrams.md](./02-architecture-diagrams.md#3-microservices-architecture-diagram) |
| 7 | Service Responsibility Matrix | [03-service-boundaries-and-data.md](./03-service-boundaries-and-data.md#1-service-responsibility-matrix) |
| 8 | Bounded Context Definitions & Split Evaluation | [03-service-boundaries-and-data.md](./03-service-boundaries-and-data.md#2-bounded-context-definitions--service-split-evaluation) |
| 9 | Database Ownership Matrix | [03-service-boundaries-and-data.md](./03-service-boundaries-and-data.md#3-database-ownership-matrix) |
| 10 | Synchronous vs Asynchronous Communication Matrix | [03-service-boundaries-and-data.md](./03-service-boundaries-and-data.md#4-synchronous-vs-asynchronous-communication-matrix) |
| 11 | Order Lifecycle & Payment Lifecycle Diagrams | [04-saga-events-and-resilience.md](./04-saga-events-and-resilience.md#1-order-and-payment-lifecycle-state-machines) |
| 12 | Saga Orchestration Sequence Diagram | [04-saga-events-and-resilience.md](./04-saga-events-and-resilience.md#2-saga-orchestration-sequence-diagram) |
| 13 | Failure & Recovery Scenarios | [04-saga-events-and-resilience.md](./04-saga-events-and-resilience.md#3-failure-and-recovery-scenarios) |
| 14 | Kafka Event Catalog | [04-saga-events-and-resilience.md](./04-saga-events-and-resilience.md#4-kafka-event-catalog) |
| 15 | API Contract Strategy | [05-api-security-and-deployment.md](./05-api-security-and-deployment.md#1-api-contract-strategy) |
| 16 | Security Architecture | [05-api-security-and-deployment.md](./05-api-security-and-deployment.md#2-security-architecture) |
| 17 | Deployment Architecture | [05-api-security-and-deployment.md](./05-api-security-and-deployment.md#3-deployment-architecture) |
| 18 | Architecture Decision Records (ADRs) | [06-architecture-decision-records.md](./06-architecture-decision-records.md) |
| — | Prioritized Implementation Roadmap | [07-implementation-roadmap.md](./07-implementation-roadmap.md) |

## Phase 2 UI/UX Design System

| Deliverable | Document |
| :--- | :--- |
| Design Tokens (Typography, Light/Dark HSL, Contrast) | [design-tokens.md](../conductor/design-tokens.md) |
| UI/UX Design System & Component Standards | [design-system.md](./design-system.md) |
| Routes, Pages & Portal Architecture | [routes-and-pages.md](./routes-and-pages.md) |

## Phase 3 Local Development & Monorepo

| Deliverable | Document |
| :--- | :--- |
| Local Development, Startup & Build Commands | [local-development.md](./local-development.md) |

## Phase 4 Identity Service & API Gateway

| Deliverable | Document |
| :--- | :--- |
| Authentication, Gateway Routing & Security Flow | [auth-and-security-flow.md](./auth-and-security-flow.md) |
| Identity Service & API Gateway API Contract (`v1`) | [identity-api.md](../contracts/openapi/identity-api.md) |

## Phase 5 Catalog Service

| Deliverable | Document |
| :--- | :--- |
| Catalog Service Architecture & Sample API Usage | [catalog-service.md](./catalog-service.md) |
| Catalog Service API Contract (`v1`) | [catalog-api.md](../contracts/openapi/catalog-api.md) |

## Phase 6 Cart & Inventory Services

| Deliverable | Document |
| :--- | :--- |
| Cart & Inventory Architecture & Concurrency Guide | [cart-and-inventory.md](./cart-and-inventory.md) |
| Cart & Inventory API Contracts (`v1`) | [cart-inventory-api.md](../contracts/openapi/cart-inventory-api.md) |

## Phase 7 Order Service & Orchestrated Saga

| Deliverable | Document |
| :--- | :--- |
| Order Service, Snapshots & Orchestrated Saga Guide | [order-saga.md](./order-saga.md) |
| Order Service API Contract (`v1`) | [order-api.md](../contracts/openapi/order-api.md) |

## Phase 8 Payment Service

| Deliverable | Document |
| :--- | :--- |
| Payment Service Architecture, Webhooks & Reconciliation | [payment-service.md](./payment-service.md) |
| Payment Service API Contract (`v1`) | [payment-api.md](../contracts/openapi/payment-api.md) |

## Phase 9 Kafka Event-Driven Architecture

| Deliverable | Document |
| :--- | :--- |
| Kafka Topics, Outbox Relay, Idempotency & DLQ Architecture | [kafka-architecture.md](./kafka-architecture.md) |

## Phase 10 Notification Service

| Deliverable | Document |
| :--- | :--- |
| Notification Service Architecture, Isolation & Email Adapter | [notification-service.md](./notification-service.md) |
| Notification Service API Contract (`v1`) | [notification-api.md](../contracts/openapi/notification-api.md) |

## Phase 11 CommerceAdda React Frontend

| Deliverable | Document |
| :--- | :--- |
| Multi-Portal Frontend Architecture, Auth & Design Token Guide | [frontend-guide.md](./frontend-guide.md) |

## Phase 12 Reliability & Production Readiness

| Deliverable | Document |
| :--- | :--- |
| Reliability, Resilience4j, Caching, Observability & Verification Report | [reliability-report.md](./reliability-report.md) |
| Load & Rate-Limit Scripts (`k6`) | [scripts/load/README.md](../scripts/load/README.md) |

## Phase 13 AWS Deployment Preparation

| Deliverable | Document |
| :--- | :--- |
| AWS Deployment Architecture, OIDC CI/CD, Runbook & Cost Drivers | [aws-deployment.md](./aws-deployment.md) |
| Modular Terraform IaC (`ECS`, `ALB`, `ECR`, `RDS`, `ElastiCache`, `MSK`, `CloudFront`, `ACM`) | [infrastructure/terraform/](../infrastructure/terraform/versions.tf) |

## Track 14 Principal Engineer Review

| Deliverable | Document |
| :--- | :--- |
| 10-Point Architecture Audit & 10 Technical Interview Questions | [principal-engineer-review.md](./principal-engineer-review.md) |
