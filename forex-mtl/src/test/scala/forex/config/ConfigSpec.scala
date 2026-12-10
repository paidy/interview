package forex.config

import scala.concurrent.duration._

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import pureconfig.ConfigSource
import pureconfig.generic.auto._

class ConfigSpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private def ratesConfig(
      maxAge: FiniteDuration = 5.minutes,
      refreshInterval: FiniteDuration = 3.minutes,
      requestTimeout: FiniteDuration = 10.seconds,
      maxRetries: Int = 1,
      retryDelay: FiniteDuration = 60.seconds,
      dailyQuota: Int = 1000
  ): Either[String, RatesConfig] =
    RatesConfig.of(maxAge, refreshInterval, requestTimeout, maxRetries, retryDelay, dailyQuota)

  test("application.conf loads with the shipped rates settings") {
    val config = Config.load[IO]("app").unsafeRunSync()

    Right(config.rates) shouldBe ratesConfig()
  }

  test("RatesConfig.of rejects settings that break a rule and names the rule") {
    List(
      ("a retry delay of zero", ratesConfig(retryDelay = 0.seconds), "retry-delay must be positive"),
      (
        "a refresh interval only as long as a failed call, the retry delay and the retry",
        ratesConfig(refreshInterval = 80.seconds, dailyQuota = 3000),
        "retries must finish before the next refresh"
      ),
      (
        "a max age reached by a refresh interval and a failed refresh with its retry",
        ratesConfig(maxAge = 3.minutes + 80.seconds),
        "a refresh and its retries must finish before cached rates turn stale"
      ),
      (
        "a daily quota one call short of the worst case",
        ratesConfig(dailyQuota = 961),
        "refreshing must stay within the daily quota"
      )
    ).foreach {
      case (description, result, rule) =>
        Given(s"settings with $description")
        When("a rates config is made from them")
        Then("it is rejected")
        val message = result.swap.getOrElse(fail("the settings were accepted"))

        And(s"the message says $rule")
        message should include(rule)
    }
  }

  test("a config that breaks a rule fails to load") {
    List(
      "app.rates.refresh-interval = 5 minutes" ->
        "a refresh and its retries must finish before cached rates turn stale",
      """app.one-frame.uri = "localhost:8081"""" -> "must be http or https with a host",
      """app.one-frame.uri = "http://:8081"""" -> "must be http or https with a host"
    ).foreach {
      case (setting, rule) =>
        Given(s"application.conf with $setting")
        val source = ConfigSource.string(setting).withFallback(ConfigSource.default)

        When("it is loaded")
        val result = source.at("app").load[ApplicationConfig]

        Then("loading fails")
        val message = result.swap.map(_.prettyPrint()).getOrElse(fail("the config loaded"))

        And(s"the failure says $rule")
        message should include(rule)
    }
  }

}
