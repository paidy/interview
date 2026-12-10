package forex.programs.rates

import scala.concurrent.duration._

import forex.programs.rates.errors.Error
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class GetRateProgramSpec extends AnyFunSuite with Matchers with GivenWhenThen with GetRateProgramFixture {

  test("a fresh rate is returned") {
    Given("a service whose rates are one minute old")
    When("the program is asked for EUR/GBP")
    val result = getEurGbp(serviceWithRatesAged(1.minute))

    Then("it returns the service's EUR/GBP rate")
    result shouldBe Right(rateFor(eurGbp, 1.minute))
  }

  test("a rate exactly the maximum age old is returned") {
    Given("a service whose rates are exactly five minutes old")
    When("the program is asked for EUR/GBP")
    val result = getEurGbp(serviceWithRatesAged(maxAge))

    Then("it returns the service's EUR/GBP rate")
    result shouldBe Right(rateFor(eurGbp, maxAge))
  }

  test("a rate just over the maximum age is stale") {
    Given("a service whose rates are five minutes and one millisecond old")
    When("the program is asked for EUR/GBP")
    val result = getEurGbp(serviceWithRatesAged(maxAge + 1.milli))

    Then("it returns a stale rate error carrying that age")
    result shouldBe Left(Error.StaleRate(maxAge + 1.milli))
  }

  test("a missing rate gives the not available yet error") {
    Given("a service with no rates")
    When("the program is asked for EUR/GBP")
    val result = getEurGbp(emptyService)

    Then("it returns a not available yet error")
    result shouldBe Left(Error.RateNotAvailableYet)
  }

}
