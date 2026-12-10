package forex.programs.rates

import scala.concurrent.duration._

import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class RefreshRatesProgramSpec extends AnyFunSuite with Matchers with GivenWhenThen with RefreshRatesProgramFixture {

  test("a successful fetch stores the rates with a single call") {
    Given("One-Frame answers with rates")
    When("a refresh runs")
    val (_, calls, stored) = run(ratesConfig(), ok)(_.refresh)

    Then("One-Frame was called once, at the start")
    calls shouldBe Vector(Duration.Zero)

    And("the rates for USD/JPY and EUR/GBP are stored")
    stored shouldBe bothRatesStored
  }

  test("a failed fetch is retried after the retry delay and the retry's rates are stored") {
    Given("One-Frame fails, then answers with rates")
    When("a refresh runs")
    val (_, calls, stored) = run(ratesConfig(), failed, ok)(_.refresh)

    Then("the retry was called one retry delay after the first call")
    calls shouldBe Vector(Duration.Zero, retryDelay)

    And("the rates for USD/JPY and EUR/GBP are stored")
    stored shouldBe bothRatesStored
  }

  test("when every attempt fails there are max-retries + 1 calls, a retry delay apart, and nothing is stored") {
    Given("a config with two retries and One-Frame failing every time")
    val twoRetries = ratesConfig(maxAge = 10.minutes, maxRetries = 2, dailyQuota = 2000)

    When("a refresh runs")
    val (_, calls, stored) = run(twoRetries, failed, failed, failed)(_.refresh)

    Then("One-Frame was called three times, each one retry delay after the previous call")
    calls shouldBe Vector(Duration.Zero, retryDelay, 2 * retryDelay)

    And("nothing is stored")
    stored shouldBe nothingStored
  }

  test("refreshForever refreshes at each tick counted from the start, also after a refresh that needed a retry") {
    Given("One-Frame fails at the first tick, then answers with rates")
    When("the program refreshes forever for three and a half intervals")
    val (outcome, calls, stored) =
      run(ratesConfig(), failed, ok, ok, ok)(refreshForeverFor(3 * interval + interval / 2))

    Then("the first tick's call and its retry came one interval and one retry delay after the start")
    calls.take(2) shouldBe Vector(interval, interval + retryDelay)

    And("the following calls came exactly at the second and third ticks")
    calls.drop(2) shouldBe Vector(2 * interval, 3 * interval)

    And("the rates for USD/JPY and EUR/GBP are stored")
    stored shouldBe bothRatesStored

    And("the program was still refreshing when it was cancelled")
    outcome.isCanceled shouldBe true
  }

  test("a refresh that fails after an earlier success keeps the earlier rates") {
    Given("One-Frame answers with rates at the first tick, then fails the second tick's call and its retry")
    When("the program refreshes forever for two and a half intervals")
    val (_, calls, stored) =
      run(ratesConfig(), ok, failed, failed)(refreshForeverFor(2 * interval + interval / 2))

    Then("One-Frame was called at the first tick, then at the second tick and once more a retry delay later")
    calls shouldBe Vector(interval, 2 * interval, 2 * interval + retryDelay)

    And("the rates for USD/JPY and EUR/GBP from the first tick are still stored")
    stored shouldBe bothRatesStored
  }

  test("refreshForever skips ticks missed during an overrun and resumes at the next future tick") {
    Given("One-Frame takes two intervals and 17 seconds to answer the first tick's call")
    When("the program refreshes forever for four and a half intervals")
    val (outcome, calls, stored) =
      run(ratesConfig(), okAfter(2 * interval + 17.seconds), ok)(refreshForeverFor(4 * interval + interval / 2))

    Then("the next call came at the fourth tick, skipping the second and third")
    calls shouldBe Vector(interval, 4 * interval)

    And("the rates for USD/JPY and EUR/GBP are stored")
    stored shouldBe bothRatesStored

    And("the program was still refreshing when it was cancelled")
    outcome.isCanceled shouldBe true
  }

}
