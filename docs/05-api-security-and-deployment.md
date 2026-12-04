# 05 — API Contract Strategy, Security & Deployment Architecture

## 1. API Contract Strategy

- **Base Path & Versioning:** All public endpoints are versioned under `/api/v1/**` (e.g., `/api/v1/auth/**`, `/api/v1/products/**`, `/api/v1/orders/**`).
- **Standard Error Format (RFC 7807 `ProblemDetail`):**
  Every `4xx` / `5xx` response across Gateway and services returns `type`, `title`, `status`, `detail`, `instance`, `correlationId`, and `timestamp`.
- **Required Headers:**
  - `X-Correlation-Id`: Generated at `api-gateway` if absent; propagated across all HTTP calls, Kafka headers, and MDC logs.
  - `Idempotency-Key`: Required on `POST /api/v1/orders` and `POST /api/v1/payments`.
- **Pagination & Filtering:** Standard Spring Data query params (`page`, `size`, `sort`) returning `{ content, page, size, totalElements, totalPages }`.
- **OpenAPI / Swagger:** Every service exposes `/v3/api-docs` via `springdoc-openapi`, aggregated at `api-gateway`.

---

## 2. Security Architecture

### Authentication & Token Lifecycle
1. **Password Storage:** `BCryptPasswordEncoder` (strength 10+). Raw passwords are never logged or persisted.
2. **Access Tokens:** Short-lived signed JWT (`15m`) containing `sub` (`userId`), `roles` (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`), and `iat`/`exp`.
3. **Refresh Tokens:** Opaque cryptographically random tokens. Delivered via `HttpOnly`, `Secure`, `SameSite=Lax` cookie; **only the SHA-256 hash** is stored in `identity_db.refresh_tokens` with `token_family_id` for rotation and reuse detection.
4. **Logout & Revocation:** Logout revokes the active refresh token family immediately.

### Authorization & IDOR Prevention
- **Gateway Enforcement:** `api-gateway` validates JWT signatures and injects trusted `X-User-Id` and `X-User-Roles` headers downstream (stripping any client-spoofed `X-User-*` headers).
- **Method-Level RBAC:** `@PreAuthorize` guards admin/ops/seller endpoints.
- **Ownership Validation (IDOR):** Every user address, cart, order, and seller product mutation verifies that `authenticatedUserId` (or `sellerId`) owns the target resource.
- **Rate Limiting:** Redis Token-Bucket `RequestRateLimiter` on `api-gateway` (stricter limits on `/api/v1/auth/**`).
- **Webhook Security:** Payment webhooks require HMAC-SHA256 signature verification (`X-Webhook-Signature`) and replay/duplicate checks.

---

## 3. Deployment Architecture

### Local Development (Docker Compose)
- `infrastructure/docker-compose.yml` runs PostgreSQL 16 (7 isolated DBs), Apache Kafka (KRaft single broker), Redis 7, Prometheus, and Grafana.
- Services and `frontend/` run locally via Maven/Vite or containerized for integration testing.

### AWS Production Reference Architecture (Phase 13)

```mermaid
flowchart TB
    Users["Users"] -->|"DNS + TLS"| R53["Route 53 + ACM"]
    R53 -->|"Static Assets"| S3["S3 + CloudFront<br/>(frontend/)"]
    R53 -->|"API Traffic"| ALB["Application Load Balancer"]

    subgraph VPC["AWS VPC (Public + Private Subnets)"]
        ALB --> ECS_GW["ECS Fargate: api-gateway"]
        ECS_GW --> ECS_SVC["ECS Fargate: 7 Backend Services"]
        ECS_SVC --> RDS[("Amazon RDS PostgreSQL<br/>Multi-AZ")]
        ECS_SVC --> Redis[("Amazon ElastiCache Redis")]
        ECS_SVC <--> MSK(("Amazon MSK / Managed Kafka"))
        ECS_SVC --> SM["AWS Secrets Manager"]
        ECS_SVC --> CW["CloudWatch Logs & Metrics"]
    end
```

- **CI/CD:** GitHub Actions authenticating to AWS via **OIDC** (no long-lived IAM access keys), pushing images to **Amazon ECR**, and running Flyway migrations before rolling ECS Fargate updates.
