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
  rate.

## One-Frame, as observed

- Errors come back as HTTP 200 with `{"error": ...}`, so failure is detected
  from the body.
- A pair it has no rate for (such as USDUSD) is omitted silently, so the client
  checks that every requested pair is present.
- `time_stamp` is the current time on every call.
- Past the quota it answers `{"error": "Quota reached"}`. A batch of pairs
  counts as one call. Rejected calls (invalid pair, bad token) did not count.
