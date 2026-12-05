# CommerceAdda Load & Rate-Limit Scripts (`k6`)

These scripts exercise the API Gateway (`http://localhost:8080` by default) across read-heavy catalog traffic, checkout bursts, and Redis rate-limit enforcement.

## Scripts

| Script | Purpose | Target Thresholds |
| :--- | :--- | :--- |
| `storefront-browse.js` | Catalog listing, categories, and cached product slug reads | `p95 < 500ms`, `< 1%` errors |
| `checkout-spike.js` | Authenticated idempotent checkout burst (`Idempotency-Key` + JWT) | `p95 < 1500ms` |
| `gateway-rate-limit.js` | Burst probe verifying Redis token-bucket HTTP `429` enforcement | Confirms `429` backpressure |

## Running with Docker (`grafana/k6`)

```bash
docker run --rm -i -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run - < scripts/load/storefront-browse.js
docker run --rm -i -e BASE_URL=http://host.docker.internal:8080 grafana/k6 run - < scripts/load/gateway-rate-limit.js
```

## Validating Script Syntax Locally

```bash
docker run --rm -v "${PWD}/scripts/load:/scripts:ro" grafana/k6 inspect /scripts/storefront-browse.js
```
