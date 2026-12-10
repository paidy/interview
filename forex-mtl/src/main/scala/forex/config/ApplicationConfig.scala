package forex.config

import scala.concurrent.duration._

import org.http4s.Uri
import pureconfig.ConfigReader
import pureconfig.error.UserValidationFailed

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
    token: String
)

sealed abstract case class RatesConfig(
    maxAge: FiniteDuration,
    refreshInterval: FiniteDuration,
    requestTimeout: FiniteDuration,
    maxRetries: Int,
    retryDelay: FiniteDuration,
    dailyQuota: Int
)

object RatesConfig {

  private val MaxDuration: FiniteDuration = 1.day
  private val MaxRetries: Int             = 10

  def of(
      maxAge: FiniteDuration,
      refreshInterval: FiniteDuration,
      requestTimeout: FiniteDuration,
      maxRetries: Int,
      retryDelay: FiniteDuration,
      dailyQuota: Int
  ): Either[String, RatesConfig] = {
    val outOfRange = List(
      outOfDurationRange("max-age", maxAge),
      outOfDurationRange("refresh-interval", refreshInterval),
      outOfDurationRange("request-timeout", requestTimeout),
      outOfDurationRange("retry-delay", retryDelay),
      Option.when(maxRetries < 0 || maxRetries > MaxRetries)(
        s"max-retries must be between 0 and $MaxRetries, got $maxRetries"
      )
    ).flatten

    if (outOfRange.nonEmpty) Left(outOfRange.mkString("; "))
    else {
      val attempts   = maxRetries + 1
      val window     = requestTimeout * attempts.toLong + retryDelay * maxRetries.toLong
      val refreshes  = (1.day.toNanos + refreshInterval.toNanos - 1) / refreshInterval.toNanos + 1
      val dailyCalls = refreshes * attempts

      val problems = List(
        Option.when(window >= refreshInterval)(
          s"retries must finish before the next refresh: the worst-case failed window of $window " +
            s"must be less than refresh-interval $refreshInterval"
        ),
        Option.when(refreshInterval + window >= maxAge)(
          s"a refresh and its retries must finish before cached rates turn stale: refresh-interval " +
            s"$refreshInterval + the worst-case failed window of $window must be less than max-age $maxAge"
        ),
        Option.when(dailyCalls > dailyQuota)(
          s"refreshing must stay within the daily quota: up to $dailyCalls calls a day exceed daily-quota $dailyQuota"
        )
      ).flatten

      if (problems.nonEmpty) Left(problems.mkString("; "))
      else
        Right(
          new RatesConfig(
            maxAge,
            refreshInterval,
            requestTimeout,
            maxRetries,
            retryDelay,
            dailyQuota
          ) {}
        )
    }
  }

  private def outOfDurationRange(name: String, value: FiniteDuration): Option[String] =
    Option.when(value <= Duration.Zero || value > MaxDuration)(
      s"$name must be positive and at most $MaxDuration, got $value"
    )

  implicit val reader: ConfigReader[RatesConfig] =
    ConfigReader
      .forProduct6(
        "max-age",
        "refresh-interval",
        "request-timeout",
        "max-retries",
        "retry-delay",
        "daily-quota"
      )(of)
      .emap(_.left.map(UserValidationFailed(_)))

}
