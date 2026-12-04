# Track 5 Plan: Phase 5 — Catalog Service

- [x] Branch `feat/track-5-catalog-service` from synced `main`
- [x] Add `jjwt` and Testcontainers dependencies, Flyway `V2__catalog_schema.sql` with DB indexes, and `V3__catalog_seed_data.sql`
- [x] Implement domain entities, repositories, dynamic JPA Specifications (search/filter/sort/pagination), JWT security, and seller ownership validation
- [x] Implement public, seller, and admin catalog REST controllers, DTO validation, `X-Correlation-Id`, and RFC 7807 `ProblemDetail` error handling
- [x] Add unit tests and Testcontainers PostgreSQL integration tests
- [x] Document catalog architecture, sample requests, and API contracts (`docs/catalog-service.md`, `contracts/openapi/catalog-api.md`)
- [x] Run `mvn -B clean test` for `catalog-service` (9/9 passing) and verify zero `CommerceHub` occurrences
- [x] Commit Track 5 on `feat/track-5-catalog-service`
