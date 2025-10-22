package forex.config

import scala.concurrent.duration.FiniteDuration

case class ApplicationConfig(
    http: HttpConfig,
    oneframe: OneFrameConfig,
    redis: RedisConfig,
    cache: CacheConfig,
    prefetch: PrefetchConfig
)

case class HttpConfig(
    host: String,
    port: Int,
    timeout: FiniteDuration
)

case class OneFrameConfig(
  baseUrl: String,
  token: String,
  requestTimeoutMs: Int,
  batchSize: Int
)

case class RedisConfig(
  host: String,
  port: Int,
  ttlMinutes: Int
)

case class CacheConfig(
  ttlMinutes: Int,
  maxSize: Int
)

case class PrefetchConfig(
  enabled: Boolean,
  intervalMinutes: Int,
  hotPairs: List[String]
)