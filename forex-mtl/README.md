# Forex Proxy Service

A high-performance Forex exchange rate proxy service built with Scala, Cats Effect, and http4s. This service acts as a caching layer between clients and the OneFrame API, providing fast access to currency exchange rates with automatic caching and multi-pair support.

## Features

- **High Performance**: Built with Cats Effect for non-blocking, asynchronous operations
- **Caching Layer**: In-memory cache with configurable TTL (default: 3 minutes)
- **Multi-Pair Support**: Request multiple currency pairs in a single API call
- **Rate Limiting**: Supports 10,000+ requests per day with a single API token
- **Fresh Data**: Ensures exchange rates are not older than 5 minutes
- **RESTful API**: Clean HTTP interface with JSON responses
- **Type Safety**: Full type safety with Scala's type system
- **Error Handling**: Comprehensive error handling and validation

## Technology Stack

- **Scala 2.13.12**: Modern functional programming language
- **Cats Effect 2.5.5**: Functional effect system for asynchronous programming
- **http4s**: Type-safe HTTP client and server
- **Circe**: JSON encoding/decoding
- **PureConfig**: Type-safe configuration management
- **MUnit**: Testing framework with Cats Effect support

## Prerequisites

- Java 8 or higher
- SBT (Scala Build Tool) 1.5.0 or higher
- Docker (optional, for running OneFrame API)

## Quick Start

### 1. Clone the Repository

```bash
git clone https://github.com/bhuveshgautam/interview.git
cd forex-mtl
```

### 2. Start the OneFrame API (Docker)

```bash
docker pull paidyinc/one-frame
docker run -p 8080:8080 paidyinc/one-frame
```

### 3. Run the Forex Proxy Service

```bash
sbt run
```

The service will start on `http://localhost:8081`

### 4. Test the API

```bash
# Single currency pair
curl "http://localhost:8081/rates?pair=USDJPY"

# Multiple currency pairs
curl "http://localhost:8081/rates?pair=USDJPY&pair=EURUSD&pair=GBPUSD"
```

## Configuration

The service is configured via `src/main/resources/application.conf`:

```hocon
app {
  http {
    host = "0.0.0.0"
    port = 8081
    timeout = 40 seconds
  }
  one-frame {
    uri = "http://localhost:8080/rates"
    token = "10dc303535874aeccc86a8251e6992f5"
    timeout = 5 seconds
    cache-ttl = 3 minutes
  }
}
```

### Configuration Options

- **http.host**: Server host (default: "0.0.0.0")
- **http.port**: Server port (default: 8081)
- **http.timeout**: HTTP request timeout (default: 40 seconds)
- **one-frame.uri**: OneFrame API endpoint
- **one-frame.token**: API authentication token
- **one-frame.timeout**: OneFrame API timeout (default: 5 seconds)
- **one-frame.cache-ttl**: Cache time-to-live (default: 3 minutes)

## API Documentation

### Get Exchange Rates

**Endpoint:** `GET /rates`

**Query Parameters:**
- `pair` (required, multiple): Currency pairs in format `FROMTO` (e.g., `USDJPY`, `EURUSD`)

**Supported Currency Pairs:**
- USD (US Dollar)
- EUR (Euro)
- JPY (Japanese Yen)
- GBP (British Pound)
- CHF (Swiss Franc)
- AUD (Australian Dollar)
- CAD (Canadian Dollar)
- NZD (New Zealand Dollar)

**Response Format:**
```json
[
  {
    "from": "USD",
    "to": "JPY",
    "bid": 150.25,
    "ask": 150.35,
    "price": 150.30,
    "timestamp": "2024-01-15T10:30:00Z"
  }
]
```

**Example Requests:**

```bash
# Single pair
curl "http://localhost:8081/rates?pair=USDJPY"

# Multiple pairs
curl "http://localhost:8081/rates?pair=USDJPY&pair=EURUSD&pair=GBPUSD"

# Invalid pair (returns 400 Bad Request)
curl "http://localhost:8081/rates?pair=INVALID"
```

**Response Codes:**
- `200 OK`: Successful response with exchange rates
- `400 Bad Request`: Invalid currency pair or missing parameters
- `500 Internal Server Error`: Server error

## Development

### Project Structure

```
src/
├── main/
│   ├── scala/forex/
│   │   ├── config/          # Configuration classes
│   │   ├── domain/          # Domain models (Rate, Currency, etc.)
│   │   ├── http/            # HTTP routes and handlers
│   │   ├── programs/        # Business logic
│   │   ├── services/        # External service integrations
│   │   └── Main.scala       # Application entry point
│   └── resources/
│       └── application.conf # Configuration file
└── test/
    └── scala/forex/         # Unit and integration tests
```

### Running Tests

```bash
# Run all tests
sbt test

# Run specific test
sbt "testOnly forex.http.RatesHttpRoutesSpec"

# Run tests with coverage
sbt coverage test coverageReport
```

### Building

```bash
# Compile
sbt compile

# Package
sbt package

# Create fat JAR
sbt assembly
```

### Code Quality

The project uses:
- **Scalafmt**: Code formatting
- **Scalafix**: Code linting
- **MUnit**: Testing framework

```bash
# Format code
sbt scalafmt

# Check formatting
sbt scalafmtCheck

# Run linting
sbt scalafix
```

## Architecture

### Design Patterns

- **Tagless Final**: Effect type abstraction for better testability
- **Dependency Injection**: Manual DI through constructor injection
- **Repository Pattern**: Abstracted data access layer
- **CQRS**: Command Query Responsibility Segregation

### Key Components

1. **Main**: Application entry point and server setup
2. **Module**: Dependency injection and service wiring
3. **RatesHttpRoutes**: HTTP route handlers
4. **RatesProgram**: Business logic orchestration
5. **OneFrameService**: External API integration
6. **Cache**: In-memory caching layer

### Caching Strategy

- **Cache TTL**: 3 minutes (configurable)
- **Cache Implementation**: Thread-safe `TrieMap`
- **Cache Key**: Currency pair (e.g., "USDJPY")
- **Cache Invalidation**: Automatic expiration

## Performance

- **Throughput**: 10,000+ requests per day
- **Response Time**: < 100ms for cached responses
- **Concurrency**: Non-blocking I/O with Cats Effect
- **Memory Usage**: Efficient in-memory caching

## Monitoring and Logging

The service uses Logback for logging with configurable log levels. Logs include:
- Request/response logging
- Cache hit/miss statistics
- Error tracking
- Performance metrics

## Troubleshooting

### Common Issues

1. **Port Already in Use**
   ```bash
   # Find process using port 8081
   lsof -i :8081
   
   # Kill process
   kill -9 <PID>
   ```

2. **OneFrame API Not Available**
   - Ensure Docker container is running
   - Check OneFrame API is accessible at `http://localhost:8080`
   - Verify API token is correct

3. **Cache Issues**
   - Check cache TTL configuration
   - Monitor cache hit/miss ratios in logs

### Debug Mode

Enable debug logging by setting log level to DEBUG in `logback.xml`:

```xml
<logger name="forex" level="DEBUG"/>
```

## Contributing

1. Fork the repository
2. Create a feature branch
3. Make your changes
4. Add tests for new functionality
5. Ensure all tests pass
6. Submit a pull request

## License

[Add your license information here]

## Support

For issues and questions:
- Create an issue in the repository
- Check the troubleshooting section
- Review the API documentation