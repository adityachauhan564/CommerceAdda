# CommerceAdda — Authentication, Gateway Routing & Security Flow

This document describes the Phase 4 (Track 4) implementation of `identity-service` (`services/identity-service`) and `api-gateway` (`services/api-gateway`) for **CommerceAdda**.

---

## 1. End-to-End Authentication & Token Lifecycle

```mermaid
sequenceDiagram
    autonumber
    actor Client as Browser / Frontend
    participant GW as api-gateway (:8080)
    participant Redis as Redis (:6379)
    participant ID as identity-service (:8081)
    participant DB as PostgreSQL (identity_db)

    Client->>GW: POST /api/v1/auth/login (email, password)
    GW->>GW: CorrelationIdWebFilter sets X-Correlation-Id
    GW->>GW: GatewayJwtAuthWebFilter strips X-User-* / X-Seller-Id
    GW->>Redis: RedisRateLimit (5 req/s, burst 10 by IP)
    GW->>ID: Forward /api/v1/auth/login + X-Correlation-Id
    ID->>DB: Lookup user by email, verify BCrypt (strength 10)
    ID->>DB: Check approved seller_id; store SHA-256(refreshToken) + familyId
    ID-->>GW: 200 OK (JWT accessToken 15m + Set-Cookie: commerceadda_refresh HttpOnly)
    GW-->>Client: 200 OK + X-Correlation-Id + Set-Cookie

    Client->>GW: GET /api/v1/users/me/addresses (Authorization: Bearer JWT)
    GW->>GW: Strip client X-User-*, validate JWT signature & exp
    GW->>GW: Inject trusted X-User-Id, X-User-Roles, X-User-Email, X-Seller-Id
    GW->>ID: Forward request + trusted headers + X-Correlation-Id
    ID->>ID: JwtAuthenticationFilter validates Bearer JWT & @AuthenticationPrincipal
    ID->>DB: SELECT * FROM addresses WHERE user_id = :authenticatedUserId
    ID-->>Client: 200 OK (only caller's addresses)
```

---

## 2. Token Design & Refresh Reuse Detection

### Access Tokens (Stateless JWT)
- **Signing:** HMAC-SHA (`jjwt 0.12.6`) using `JWT_SECRET` (enforced `>= 32` bytes at startup in both `JwtService` and `GatewayJwtService`).
- **TTL:** `15 minutes` (`900,000 ms`, configurable via `JWT_ACCESS_EXPIRATION_MS`).
- **Claims:**
  - `sub`: `userId` (UUID)
  - `email`: normalized lowercase user email
  - `roles`: sorted list of roles (`CUSTOMER`, `SELLER`, `ADMIN`, `OPERATIONS`)
  - `sellerId`: included only when the user has a `sellers` row with status `APPROVED`
  - `jti`, `iat`, `exp`

### Refresh Tokens (Opaque + SHA-256 + Family Rotation)
- **Generation:** 48 cryptographically random bytes encoded as URL-safe Base64 (`TokenHashUtil.generateOpaqueToken()`).
- **Storage:** Only the 64-character hex **SHA-256 digest** is persisted in `identity_db.refresh_tokens` (`token_hash`). If the database is leaked, raw refresh tokens cannot be recovered.
- **Transport:** `HttpOnly`, `SameSite=Lax`, path-scoped (`/api/v1/auth`), `Secure=true` in production (`COOKIE_SECURE=false` in `local` profile) cookie `commerceadda_refresh`.
- **Rotation & Reuse Detection (`AuthService.refresh`):**
  1. Every `/api/v1/auth/refresh` call hashes the presented cookie and looks up `refresh_tokens`.
  2. If the token has already been revoked (`revoked_at IS NOT NULL`), it signals **token theft / replay**. `AuthService` immediately revokes the entire `token_family_id` (`RefreshTokenRepository.revokeFamily`), invalidating both the attacker's and legitimate user's tokens in that session family, and returns `401 Unauthorized`.
  3. On valid rotation, a new refresh token is issued in the same `token_family_id`, and the old record records `revoked_at` and `replaced_by_token_id`.
- **Immediate Session Invalidation:**
  - `POST /api/v1/auth/logout` revokes the entire `token_family_id` and clears the cookie (`maxAge=0`).
  - Role changes (`AdminRoleService.updateUserRoles`) and seller status updates (`SellerService.updateSellerStatus`) call `revokeAllForUser` so old refresh tokens cannot mint stale-role access tokens.

---

## 3. Authorization, Anti-Spoofing & IDOR Prevention

1. **Header Anti-Spoofing (`GatewayJwtAuthWebFilter`):**
   - `api-gateway` unconditionally strips any incoming `X-User-Id`, `X-User-Roles`, `X-User-Email`, and `X-Seller-Id` headers on **every** request (authenticated or public) before evaluating `Authorization: Bearer ...`.
   - Only after cryptographic JWT verification does the gateway inject verified `X-User-Id`, `X-User-Roles`, `X-User-Email`, and `X-Seller-Id` headers downstream.
2. **Defense-in-Depth Authentication (`JwtAuthenticationFilter`):**
   - `identity-service` independently verifies the `Authorization: Bearer` JWT via `JwtService` instead of blindly trusting `X-User-*` headers if called directly on an internal port.
3. **Method & Route RBAC:**
   - Gateway WebFlux security (`SecurityConfig`) enforces `/api/v1/admin/users/** -> ADMIN`, `/api/v1/admin/** -> ADMIN | OPERATIONS`, and `/api/v1/seller/** -> SELLER`.
   - `identity-service` enforces `@PreAuthorize` on `SellerController` (`ADMIN`, `OPERATIONS`) and `AdminRoleController` (`ADMIN`).
4. **IDOR & Seller Ownership Checks:**
   - `AddressRepository.findByIdAndUserId(addressId, userId)` scopes every address update/delete to `@AuthenticationPrincipal AuthenticatedUser#userId()`. Cross-user access returns `404 Not Found` so object existence is not leaked.
   - `SellerService.validateSellerOwnership(userId, sellerId)` enforces both ownership (`seller.user.id == userId`) and `SellerStatus.APPROVED` (exposed at `GET /api/v1/sellers/{sellerId}/ownership-check` and reusable by downstream services).

---

## 4. API Gateway Cross-Cutting Capabilities

| Capability | Implementation | Notes |
| :--- | :--- | :--- |
| **Routing** | `services/api-gateway/src/main/resources/application.yml` | Routes `/api/v1/auth/**`, `/users/**`, `/sellers/**`, `/products/**`, `/categories/**`, `/cart/**`, `/inventory/**`, `/orders/**`, `/payments/**`, `/webhooks/payments/**`, `/notifications/**`, `/seller/**`, `/admin/**`, plus `/v3/api-docs/<service>` |
| **Correlation ID** | `CorrelationIdWebFilter` (`@Order(HIGHEST_PRECEDENCE)`) & `CorrelationIdFilter` | Preserves incoming `X-Correlation-Id` or generates a UUID; propagates downstream, echoes in response headers, populates MDC, and includes `correlationId` in every `ProblemDetail` |
| **Rate Limiting** | `RedisRateLimitGatewayFilterFactory` + `RateLimiterConfig` (`RedisRateLimiter`) | Token-bucket in Redis keyed by `user:{userId}` when authenticated or `ip:{clientIp}` otherwise; stricter limit (`5/s`, burst `10`) on `/api/v1/auth/**`; emits RFC 7807 `429` |
| **CORS** | `SecurityConfig.corsConfigurationSource()` | Externalized via `CORS_ALLOWED_ORIGINS` with `allowCredentials=true` for HttpOnly cookies |
| **RFC 7807 Errors** | `GatewayProblemSupport`, `GatewayErrorWebExceptionHandler`, `GlobalExceptionHandler` | Uniform `application/problem+json` with `type`, `title`, `status`, `detail`, `instance`, `correlationId`, `timestamp` |

---

## 5. Key Architectural Trade-Offs & Failure Modes

- **Stateless 15m JWT vs. Redis Session Lookup on Every Request:**
  - *Choice:* Short-lived (15m) stateless JWT access tokens + stateful SHA-256 refresh tokens in PostgreSQL.
  - *Trade-off:* Changing a user's roles or suspending a seller revokes all refresh tokens immediately, though an already-issued access token remains valid until its 15-minute expiry. *Alternative:* Redis JWT blocklist on `jti` (higher Redis dependency per request, easily added later if instant sub-minute revocation is required).
- **Rate Limiter Failure Mode (`RedisRateLimitGatewayFilterFactory`):**
  - *Choice:* **Fail-open** with a warning log if Redis is unreachable so a transient Redis outage does not take down checkout or browsing.
  - *Trade-off:* During a Redis outage, rate limits are temporarily unenforced. *Alternative:* Fail-closed (`503 Service Unavailable`) on `/api/v1/auth/**` for stricter brute-force protection.
- **Shared Symmetric Secret (HS256) vs. Asymmetric JWKS (RS256/EdDSA):**
  - *Choice:* Shared HMAC-SHA key (`JWT_SECRET`) configured for both `identity-service` and `api-gateway` in Phase 4 for minimal operational overhead.
  - *Alternative:* Asymmetric RS256 with a `/.well-known/jwks.json` endpoint on `identity-service` so services verify tokens using only a public key without sharing signing secrets.
