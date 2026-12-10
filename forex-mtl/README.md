# Forex proxy

A local proxy for exchange rates backed by One-Frame, for the exercise in
[Forex.md](../Forex.md).

## Running

Tested with JDK 11; the scaffold's sbt 1.8.0 does not start on JDK 27.

```
docker run -p 8081:8080 paidyinc/one-frame   # One-Frame on 8081
sbt run                                      # the proxy on 8080
curl 'localhost:8080/rates?from=USD&to=JPY'
sbt test                                     # One-Frame not needed
```

`ONE_FRAME_TOKEN` overrides the token from `application.conf`.

## Approach

The proxy is meant to be called by other internal services, so it favours
availability and fast answers: no request waits for One-Frame.

Every 3 minutes one call fetches all 72 pairs from One-Frame into memory.
Requests are answered from memory, and a rate older than 5 minutes is not
served. That is at most 481 One-Frame calls in any 24 hours, or 962 if every
refresh needs its retry, whatever the number of requests.

## Decisions

- **All pairs on a schedule, not fetched during a request.** Fetching on a
  cache miss makes a caller wait for One-Frame, needs concurrent misses to
  share one in-flight fetch, and during an outage repeats failed fetches at
  the rate of requests. A schedule keeps the cost fixed, and should be easier
  to evolve: the refresher can become a separate worker.
- **Freshness by One-Frame's `time_stamp`, not by cache age.** The timestamp
  says when the rate was produced, which is what the 5-minute rule is about.
- **All rates or none, not a partial update.** One missing or unreadable
  pair fails the whole fetch, so the cached rates always come from a single
  One-Frame answer.
- **One retry after a fixed delay, not a backoff.** With a single retry there
  is nothing to back off, and a second retry does not fit the quota.
- **A rate from a currency to itself is a 400, not 1.** One-Frame has no such
  rate, and answering 1 would mean inventing a timestamp too.
- **The first refresh runs before the server listens, not after.** A normal
  start never answers 503; a start with One-Frame down takes 60 to 80
  seconds and then answers 503 until a refresh succeeds.
- **Cats Effect 3, not the scaffold's 2**, for `TestControl`, which runs the
  refresh timing tests on a virtual clock.

## Settings

Under `app.rates` in `application.conf`:

| Setting | Default | Why |
|---|---|---|
| `max-age` | 5 minutes | from the brief |
| `daily-quota` | 1000 | from the brief |
| `request-timeout` | 10 seconds | for one whole call; a guess, One-Frame answered in 15 ms locally |
| `max-retries` | 1 | a second retry does not fit the quota |
| `retry-delay` | 60 seconds | rides out an outage of about a minute |
| `refresh-interval` | 3 minutes | the shortest whole number of minutes for which a retry fits the quota |

The configuration fails to load unless these hold:

    attempts  = max-retries + 1
    window    = attempts * request-timeout + max-retries * retry-delay
    refreshes = ceil(24 hours / refresh-interval) + 1

    window < refresh-interval                 80 s < 180 s
    refresh-interval + window < max-age       260 s < 300 s
    refreshes * attempts <= daily-quota       962 <= 1000

So a refresh and its retries finish before the next refresh and before the
cached rates turn stale, and the quota holds even if every refresh uses all
its attempts. If a refresh and its retry both fail, the service answers 503
once the rates are 5 minutes old, until the next refresh, about a minute.

Other values load too. A 4-minute interval with a 30-second delay uses at
most 722 calls but makes that 503 last about three minutes. A 2-minute
interval with no retries uses at most 721 and survives one failed refresh
without a 503, but uses all 721 every day, not only when refreshes fail.

## API

`GET /rates?from=USD&to=JPY`

```json
{"from":"USD","to":"JPY","price":0.71810472,"timestamp":"2019-01-01T00:00:00Z"}
```

Errors are `{"error": "<message>"}`: 400 when `from` or `to` is missing, not a
supported currency, or the same as the other; 503 when the cached rate is
older than `max-age` or there is none yet.

## Assumptions

1. The supported currencies are the nine in the scaffold; the brief does not
   list them.
2. The quota arithmetic counts every One-Frame call, failed ones included.
   That is conservative: calls rejected for an invalid pair or a bad token
   were observed not to count.
3. The proxy's clock and One-Frame's agree; locally they differed by 10 ms.
   With One-Frame more than 40 seconds behind, rates could turn stale while
   a refresh is being retried. With it ahead, rates would be served that
   much longer than 5 minutes.
4. If `from` or `to` is given more than once, the first value is used and
   the others are ignored.

## One-Frame, as observed

- Errors come back as HTTP 200 with `{"error": ...}`, so failure is detected
  from the body.
- A pair it has no rate for, such as USDUSD, is omitted silently, so the
  client checks that every requested pair is present.
- A request counts as one call whatever the number of pairs. Its request
  line is limited to about 4,096 bytes, which is 339 pairs, enough for 18
  currencies.
- Past the quota the answer is `{"error": "Quota reached"}`.

## Future work

For production, the refreshing and the API would be separate components
sharing a store such as Redis. More than one worker would refresh the rates,
with a distributed scheduling mechanism making sure only one does each
refresh. The quota count would live in the store, shared and kept across
restarts. API servers would only read the stored rates and scale
independently. The store then becomes critical; how redundant it must be
depends on the availability required.

Smaller items: retrying only when the cached rates are about to turn stale,
from a separate daily budget of retries; splitting the fetch beyond 18
currencies; judging freshness by fetch time as well as by One-Frame's
`time_stamp`.
