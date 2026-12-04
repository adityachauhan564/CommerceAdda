# Track 4 Specification: Phase 4 — Identity Service and API Gateway

Implement `services/identity-service` and `services/api-gateway` for **CommerceAdda**:
- **Identity Service:** Customer registration, Seller registration & approval workflow, Login/Logout, User profile, Role management (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`), Address management, BCrypt password hashing, JWT access tokens, SHA-256 hashed refresh tokens with family rotation & revocation, IDOR and seller ownership validation.
- **API Gateway:** Service routing, JWT authentication enforcement, authorization header injection (stripping spoofed `X-User-*`), CORS, Redis rate limiting, `X-Correlation-Id`, centralized RFC 7807 `ProblemDetail` errors, health checks.
- **Docs & Tests:** Unit + integration tests and documentation of auth flow, security decisions, and API contracts.
