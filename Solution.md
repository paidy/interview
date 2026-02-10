# Forex Proxy – Solution Summary

## Architecture

```mermaid
flowchart LR
  subgraph Data pipeline
    CJ[CronJob Refresher]
    OF[One-Frame API]
    S3[(AWS S3<br/>rates.json)]
    CJ -->|every 4 min| OF
    CJ -->|PUT rates.json| S3
  end

  subgraph API layer
    LB[Load Balancer]
    subgraph Pods["API pods (autoscale)"]
      P1[API Pod 1]
      P2[API Pod 2]
      P3[API Pod 3]
    end
    LB --> P1
    LB --> P2
    LB --> P3
    P1 -->|adaptive poll| S3
    P2 -->|adaptive poll| S3
    P3 -->|adaptive poll| S3
  end

  User[Users] -->|GET /rates| LB
  P1 -->|in-memory| LB
  P2 -->|in-memory| LB
  P3 -->|in-memory| LB
```

Two-binary design aligned with the design doc: a **Refresher** CronJob and a long-running **API** service.

- **Refresher:** Fetches all USD pairs from One-Frame every 4 minutes, writes JSON to S3 object `rates.json` with One-Frame timestamp in metadata.
- **S3:** Single object `rates.json` in configurable bucket. Refresher overwrites with new rates + metadata. No TTL needed.
- **API (multiple pods):** **Adaptive polling:** each pod starts with immediate sync from S3, then sleeps 4m10s, then polls S3 every 5s (checking metadata timestamp only—cheap operation). On timestamp change, fetches full rates object and updates in-memory cache. Staleness alerts: warn if data >4m30s old, error if >5m old.

Data path: One-Frame -> S3 -> in-memory cache -> HTTP response. No One-Frame calls on request path. Sync path: Refresher PUT -> S3 -> API pods detect timestamp change on next poll -> GET rates -> update cache.

## Backend Implementation

**Stack:** Scala 2.13, cats-effect 2, http4s (Blaze), circe, AWS SDK for S3 (sync client).

**Composition:** `Module.createApp` returns `Resource[F, HttpApp[F]]`: allocates S3RatesClient, builds `RatesCache` (Ref + adaptive polling), starts the polling fiber (initial fetch + periodic checks), yields an `HttpApp` that uses the cache.

**Cache layer:** `RatesCache` is a trait (getRates, updateRates). `RatesCache.make` takes S3RatesClient and S3Config (pollInterval=5s, initialDelay=4m10s, staleWarnAge=4m30s, staleAlertAge=5m). Returns `(RatesCache[F], F[Unit] syncJob)`. Polling loop: initial sync from S3 → sleep initialDelay → poll S3 metadata every pollInterval → on timestamp change, fetch full object → update cache → loop. Staleness checks on each poll. `CachedRatesInterpreter` implements the rates algebra: same-currency 1.0, direct USD lookup, inverse for to-USD, cross-rates via USD (e.g. EUR/JPY = USD/JPY / USD/EUR).

**S3 Client:** `S3RatesClient` trait with `getRates()` (fetch from S3 object + metadata), `setRates()` (write object + metadata), `getTimestamp()` (HEAD request for metadata only). Uses AWS SDK sync S3Client with configurable endpoint (LocalStack in dev/test, AWS in prod). Stores One-Frame API timestamp in object metadata key `rates-timestamp`.

**Refresher:** Standalone entrypoint `RefresherMain`. Uses OneFrameClient (all USD pairs in one batch), extracts latest timestamp from response, then S3RatesClient.setRates(rates, timestamp). No pub/sub—simple write and return. Retries and error handling around the single refresh step.

**Currency:** Domain supports all ISO 4217 codes (170+). `fromString` accepts any code in the whitelist. One-Frame fetch uses a fixed set of 9 currencies; API accepts any valid code and returns 404 for pairs not in cache.

**HTTP:** GET /rates with query params `from`, `to`. Validation via `QueryParamDecoder`; invalid or missing params yield 404. Response JSON: from, to, price, timestamp. Timeout middleware on the app.

## Testing

- **Unit:** Scala specs (RatesCache with adaptive polling, CachedRatesInterpreter, Refresher, S3RatesClient, OneFrame client). Run in Docker via `make test-unit` (Java 17 image) so no local JVM required. 31/31 tests passing.
- **E2E:** Python suite in `e2e/`: API health, valid rates, validation (4xx), auth placeholder, errors, performance, cache/sync, Refresher–S3, One-Frame connectivity. Uses LocalStack for S3 emulation. Runner discovers `test_*.py` and runs them. 11/11 test files passing.
- **Load:** Single script targets 1k RPS for 20s; pass only if 100% of requests succeed. `make load-test` brings up the stack with LocalStack S3, runs the script (20s, 100 workers), tears down. Measured ~2.8k RPS at 100% success in Docker.

## K3s deployment

Deployment to a K3s cluster (e.g. PetitoLabs) is done via plain manifests in `manifests/`:

| Resource | File | Description |
|----------|------|-------------|
| Namespace | `namespace.yaml` | `forex` |
| One-Frame | `one-frame-deployment.yaml`, `one-frame-service.yaml` | Rate provider (image: `paidyinc/one-frame:latest`); Refresher calls it |
| Forex API | `forex-api-deployment.yaml`, `forex-api-service.yaml` | Deployment (2+ replicas), image `registry.leanstax.com/forex:latest`, command `api`. Env vars: `S3_BUCKET`, `S3_KEY`, `AWS_REGION` (uses IRSA or pod service account for AWS credentials) |
| Refresher | `forex-refresher-cronjob.yaml` | CronJob every 4 min, command `refresher`. Same S3 env vars. |
| Ingress | `forex-ingress.yaml` | Host `forex.leanstax.com` → forex-api:8080, TLS via cert-manager (Let's Encrypt), ingressClassName: traefik |

**S3 Setup:** Uses AWS S3 with IRSA (IAM Roles for Service Accounts) in the cluster. Create bucket `forex-rates` in `us-east-1` (or override via env vars). Policy: `s3:GetObject`, `s3:PutObject`, `s3:HeadObject` on `arn:aws:s3:::forex-rates/*`.

**Connect to K3s (PetitoLabs):** From the infrastructure repo, start the SSH tunnel and use the local kubeconfig: `./scripts/setup-petitolabs.sh full` then `export KUBECONFIG=/path/to/petitolabs-infrastructure/k3s-kubeconfig-local.yaml`.

**Apply:** `kubectl apply -f manifests/` (from the forex repo). Optional: create a docker-registry secret in namespace `forex` for `registry.leanstax.com` and uncomment `imagePullSecrets` in the API deployment and CronJob.

**Live:** `https://forex.leanstax.com/rates?from=USD&to=EUR`

## Deliverables

- Single codebase with two runnable entrypoints (API and Refresher).
- Docker Compose for local/E2E: LocalStack (S3), One-Frame, Refresher (one-shot), API. E2E tests run in a container against the API; Refresher populates S3 before API starts (depends_on ordering).
- **K3s manifests** in `manifests/`: One-Frame, forex-api Deployment, forex-refresher CronJob, Ingress for `forex.leanstax.com`; see `manifests/README.md` for connect and apply steps.
- Makefile: build, test-unit (Docker), test-unit-local, e2e-test, load-test, all with Java 17 where relevant.
- Configuration: All S3 params overridable via env vars (`S3_BUCKET`, `S3_KEY`, `AWS_REGION`, `S3_ENDPOINT`, `S3_POLL_INTERVAL`, `S3_INITIAL_DELAY`, `S3_STALE_WARN_AGE`, `S3_STALE_ALERT_AGE`).
- Adaptive polling: API pods sync on startup, sleep 4m10s after each sync, then poll S3 every 5s until new data detected. Staleness alerts at 4m30s (warn) and 5m (error).
