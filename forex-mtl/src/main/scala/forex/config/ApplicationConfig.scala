package forex.config

import scala.concurrent.duration.FiniteDuration

case class ApplicationConfig(
    http: HttpConfig,
    rateService: RateServiceConfig
)

case class HttpConfig(
    host: String,
    port: Int,
    timeout: FiniteDuration
)

case class RateServiceConfig(
    host: String,
    port: Int,
    timeout: FiniteDuration,
    retry: Int,
    token: String
)
