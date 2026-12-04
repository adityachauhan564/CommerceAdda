# Track 4 Plan: Phase 4 — Identity Service and API Gateway

- [x] Branch `feat/track-4-identity-gateway` from synced `main`
- [x] Add `jjwt` dependency and Flyway `V2__identity_schema.sql` to `identity-service`
- [x] Implement domain entities, repositories, JWT & refresh token rotation/revocation, Auth, Profile, Address, Seller, and Admin Role APIs with IDOR checks
- [x] Implement `api-gateway` routing, JWT filter, CORS, Redis rate limiting, `X-Correlation-Id`, and RFC 7807 `ProblemDetail` error handling
- [x] Add comprehensive unit and integration tests for both services
- [x] Document auth flow, security decisions, and API contracts (`docs/auth-and-security-flow.md`, `contracts/openapi/identity-api.md`)
- [x] Run `mvn -B clean test` for both services (16/16 in `identity-service`, 8/8 in `api-gateway`)
- [x] Commit Track 4 on `feat/track-4-identity-gateway`
