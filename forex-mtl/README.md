Briefly — the solution idea (key points)

Abstract rate providers via RatesProvider (traits/interfaces): OneFrameInterpreter (live), + the ability to easily add fallback provider(s).

Caching: local in-memory cache (Caffeine or Guava) with a TTL of 5 minutes => if a pair is requested again, the service serves it from the cache without going to One-Frame. This makes it easy to exceed 1000 requests/day under real traffic (depending on the number of unique pairs).

Prefetch / background refresh: A background task (scheduler) that periodically (e.g., every 4-5 minutes) downloads/updates the most popular pairs (configurable top N). This significantly reduces the number of live calls.

Fallbacks / multi-provider: If One-Frame is exhausted, use an alternative provider (e.g., exchangerate.host or another public API). The task states that other dependencies can be included, so this is a safe path.

Security and diagnostics: metrics (counts of external calls, cache hits/misses), descriptive errors (400/404/5xx), timeouts, and retry (exponential backoff) on failures.

Why this satisfies the requirements

rate <= 5 minutes: cache TTL = 5 minutes ensures freshness.

10,000 successful requests/day with 1 token: If many clients request the same pairs (which is true for internal services), a cache + batched OneFrame requests + prefetch will yield significant gains. A worst-case scenario (10,000 unique pairs) will require a fallback to other providers or a contract with One-Frame (to increase the limit) – more on that below.

How to run:

You need run docker file:

docker compose up --build

after that you can make request in format: 

curl --location 'http://127.0.0.1:8081/rates?from=USD&to=EUR' 

or simply using postman
