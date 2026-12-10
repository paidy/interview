package forex.config

import scala.concurrent.duration.FiniteDuration

import org.http4s.Uri

case class ApplicationConfig(
    http: HttpConfig,
    oneFrame: OneFrameConfig,
    rates: RatesConfig
)

case class HttpConfig(
    host: String,
    port: Int,
    timeout: FiniteDuration
)

case class OneFrameConfig(
    uri: Uri,
    token: String,
    timeout: FiniteDuration
)

case class RatesConfig(
    maxAge: FiniteDuration
)
