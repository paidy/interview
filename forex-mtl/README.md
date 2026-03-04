# forex-mtl

A Forex rate proxy service built with Scala, Cats-Effect 2, and Http4s.
It exposes a single HTTP endpoint that returns exchange rates by fetching from
the [One-Frame](https://hub.docker.com/r/paidyinc/one-frame) service and caching results locally.

---

## How to Run

### Prerequisites

- JDK 11+
- SBT 1.8+
- Docker (for the One-Frame upstream service)

### 1. Start the One-Frame service

```bash
docker run -p 8080:8080 paidyinc/one-frame
```

### 2. Start the proxy

```bash
sbt run
```

The proxy starts on `http://localhost:8000`.

### 3. Run the tests

```bash
sbt test
```

---

## API

### `GET /rates?from={currency}&to={currency}`

Returns the exchange rate between two currencies.

**Supported currencies:** `AUD`, `CAD`, `CHF`, `EUR`, `GBP`, `NZD`, `JPY`, `SGD`, `USD`

#### Example — success

```bash
curl "http://localhost:8000/rates?from=USD&to=JPY"
```

```json
{
  "from": "USD",
  "to": "JPY",
  "price": 0.6934349309,
  "timestamp": "2021-01-01T00:00:00Z"
}
```

#### Example — same currency

```bash
curl "http://localhost:8000/rates?from=USD&to=USD"
```

```json
{
  "from": "USD",
  "to": "USD",
  "price": 1.0,
  "timestamp": "..."
}
```

### Error responses

| Scenario                                | Status | Body                                                                 |
|-----------------------------------------|--------|----------------------------------------------------------------------|
| Missing `from` or `to`                  | `400`  | `{"error": "Missing required query parameter: from/to"}`             |
| Unsupported currency (e.g. from=XXX)    | `400`  | `{"error": "[from] Unsupported Currency : XXX"}`                     |
| One-Frame token invalid / misconfigured | `500`  | `{"error": "Service token invalid"}`                                 |
| One-Frame unreachable or timed out      | `502`  | `{"error": "Rate service unavailable"}`                              |
| One-Frame quota exceeded                | `502`  | `{"error": "Rate service temporarily unavailable, try again later"}` |

---

## Configuration

All config lives in `src/main/resources/application.conf`:

```hocon
app {
  http {
    ...
  }
  rate-service {
    ...
  }
}
```

> **Note:** The API token is checked into the repo for reviewer convenience. In production it should come from an
> environment variable or secrets manager.

---

## Design Decisions & Assumptions

### Caching strategy

One-Frame allows at most **1000 requests/day**. To satisfy both this limit and the **<5 minute data freshness**
requirement, the proxy batch-fetches all 72 currency pairs (9 × 8) in a single request and stores the result in an
in-memory `Ref`.

- **TTL:** 4 minutes → at most `(60 / 4) × 24 = 360` upstream calls/day (~2.8× headroom)
- **Cache scope:** all pairs in one shot — a single cache miss refreshes rates for every pair simultaneously

> *Note: In a distributed system, we would typically rely on an external caching solution like Redis.*

### Same-currency pairs

`GET /rates?from=USD&to=USD` returns `price: 1.0` rather than an error, as this is mathematically correct and avoids an
unnecessary upstream call (One-Frame returns an empty list for same-currency pairs).

### Error mapping

One-Frame **always returns HTTP 200 OK**, even for errors. Error information is in the JSON body as `{"error": "..."}`.
The
proxy decodes the body in two passes — first as a rate list, then as an error object — and maps each case to an
appropriate HTTP status:

- `Forbidden` → our misconfiguration → `500`
- `Quota reached` / network failure → upstream problem → `502`
- Invalid / missing query params → client error → `400`

### Timeout budget

Total client timeout is `40s`. The upstream call budget is `40s × 70% / 2 retries = 14s`, leaving headroom for
middleware overhead and 1 retry.

### Supported currencies

> *Note: The OneFrame service supports a lot more Currencies than the 9 listed in the assignment. For simplicity, I have
not added them.*

All the 9 currencies listed in the assignment are supported. The `Currency` case objects are `private` — callers
interact with them only through `Currency.fromString` (returns `Either`) and `Show[Currency]`.

### Concurrency Considerations

To keep it simple. I have not explicitly implemented thread-safety, which is needed to accommodate for concurrency
in a multithreaded environment.

Common considerations include:

#### 1. Cache Stampede

If two requests arrive simultaneously after TTL expiry, both will trigger an upstream fetch. A production fix might use
a `Deferred[F, ...]` to let one request fetch while others wait (request coalescing)
