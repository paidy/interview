# Forex proxy

A local proxy for exchange rates, backed by One-Frame. See [Forex.md](../Forex.md).

## API

`GET /rates?from=USD&to=JPY`

```json
{"from":"USD","to":"JPY","price":0.71810472,"timestamp":"2019-01-01T00:00:00Z"}
```

Errors are `{"error": "<message>"}`: 400 for invalid input, 503 when the rate
cannot be provided.

## Assumptions

- Supported currencies are the nine the scaffold defines; the brief does not
  list them. Codes are case-insensitive.
- A rate from a currency to itself is a 400. One-Frame has no such rate.
- A repeated query parameter uses its first value.
- A 503 does not expose details of the upstream failure.
- Freshness is judged by One-Frame's `time_stamp`, not by when we fetched the
  rate. It is compared with our own clock, so the two clocks are assumed to
  agree to within a few seconds; locally they differed by about 10 ms. A
  One-Frame clock running behind ours would make rates look stale early.
- All pairs are fetched in one One-Frame request. Beyond 18 currencies the
  fetch would have to be split, with each request counting against the quota.
- A One-Frame call is assumed to finish within `request-timeout`. The HTTP
  client applies that timeout to waiting for the response and again to reading
  the body, and connecting has its own 10-second limit, so a call that is slow
  at every stage can take longer.
- The service starts listening only after its first refresh. With One-Frame
  down that takes until the retries are used up, 30 to 50 seconds by default,
  and it then answers 503 until a refresh succeeds.

## Scope

The service is one process with an in-memory cache. It was not split into
separately deployable components or containerised, to keep it local and
simple.

## One-Frame, as observed

- Errors come back as HTTP 200 with `{"error": ...}`, so failure is detected
  from the body.
- A pair it has no rate for (such as USDUSD) is omitted silently, so the client
  checks that every requested pair is present.
- `time_stamp` is the current time on every call.
- One request takes at most 339 pairs; 340 gives a 400 with an empty body. That
  covers up to 18 currencies (306 pairs). The nine supported need 72.
- Past the quota it answers `{"error": "Quota reached"}`. A batch of pairs
  counts as one call. Rejected calls (invalid pair, bad token) did not count.
