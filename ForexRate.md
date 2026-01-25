# Forex Rate Proxy Service

## Overview

This project is a local proxy service for retrieving foreign exchange rates.
It acts as an internal abstraction layer over a third-party Forex provider
(One-Frame), so downstream services do not need to interact directly with
external APIs.

The service is built using Scala, cats-effect, http4s, and circe, and follows
a functional and modular design.


## Key Requirements Addressed

- Retrieve exchange rates for supported currency pairs
- Ensure returned rates are no older than 5 minutes
- Support at least 10,000 requests per day using a single API token
- Work around the One-Frame service limitation of 1,000 requests per day
- Provide clear and descriptive error responses
- Handle third-party failures gracefully


## Architecture & Design

The application follows a layered design:

- **HTTP Layer**  
  Exposes a REST API for retrieving exchange rates.

- **Program Layer**  
  Orchestrates application logic and error mapping.

- **Service Layer**  
  Contains business logic, caching, and integration with third-party services.

- **Interpreter Layer**  
  Implements the One-Frame API client.

### Key Design Decisions

#### Caching
To work around the One-Frame rate limit (1,000 requests/day), the service
implements an in-memory cache with a configurable TTL (5 minutes).

- Cached rates are reused for identical currency pairs
- Fresh data is fetched once the cache expires
- This allows the service to safely handle 10,000+ requests per day

#### Functional Programming
- All side effects are modeled using `F[_]` and `cats-effect`
- No blocking calls are used
- Errors are represented explicitly using algebraic data types

#### Explicit JSON Parsing
Instead of relying on implicit HTTP JSON decoders, responses from One-Frame
are parsed explicitly from raw JSON strings. This provides clearer error
handling and avoids fragile implicit resolution, especially when working
with cats-effect 2 and http4s 0.22.

## Api Url
Get : /rates?from=USD&to=EUR

## Response
{
"from": "USD",
"to": "EUR",
"price": 0.71810472617368925,
"timestamp": "2026-01-25T06:11:05.003Z"
}

