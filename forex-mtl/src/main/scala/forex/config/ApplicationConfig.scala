package forex.config

import scala.concurrent.duration.FiniteDuration

case class ApplicationConfig(
    http: HttpConfig,
    oneFrame: OneFrameConfig,
    ratesStore: S3Config
)

case class HttpConfig(
    host: String,
    port: Int,
    timeout: FiniteDuration
)

case class OneFrameConfig(
    baseUrl: String,
    token: String,
    timeout: FiniteDuration,
    maxRetries: Int
)

case class S3Config(
    bucket: String,
    key: String,
    region: String,
    endpoint: String,
    pollInterval: FiniteDuration,
    initialDelay: FiniteDuration,
    staleWarnAge: FiniteDuration,
    staleAlertAge: FiniteDuration
)
