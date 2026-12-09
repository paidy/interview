package forex.programs.rates

import java.time.OffsetDateTime

import cats.effect.IO
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error.RateLookupFailed
import forex.services.RatesService
import forex.services.rates.errors.{ Error => RatesServiceError }
import forex.services.rates.errors.Error.OneFrameLookupFailed
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ProgramSpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private val rate = Rate(
    Rate.Pair(Currency.USD, Currency.JPY),
    Price(BigDecimal("0.71810472")),
    Timestamp(OffsetDateTime.parse("2019-01-01T00:00:00Z"))
  )

  test("returns the service's rate for the pair built from the request") {
    Given("a service that has a rate for any pair")
    val service = new RatesService[IO] {
      override def get(pair: Rate.Pair): IO[Either[RatesServiceError, Rate]] =
        IO.pure(Right(rate.copy(pair = pair)))
    }

    When("the program is asked for a rate for EUR to GBP")
    val result = Program[IO](service).get(GetRatesRequest(Currency.EUR, Currency.GBP)).unsafeRunSync()

    Then("it returns the service's rate for EUR to GBP")
    result shouldBe Right(rate.copy(pair = Rate.Pair(Currency.EUR, Currency.GBP)))
  }

  test("turns a service lookup failure into a program lookup failure") {
    Given("a service whose rate lookup fails")
    val service = new RatesService[IO] {
      override def get(pair: Rate.Pair): IO[Either[RatesServiceError, Rate]] =
        IO.pure(Left(OneFrameLookupFailed("one-frame is down")))
    }

    When("the program is asked for a rate for USD to JPY")
    val result = Program[IO](service).get(GetRatesRequest(Currency.USD, Currency.JPY)).unsafeRunSync()

    Then("it returns a program lookup failure with the same message")
    result shouldBe Left(RateLookupFailed("one-frame is down"))
  }

}
