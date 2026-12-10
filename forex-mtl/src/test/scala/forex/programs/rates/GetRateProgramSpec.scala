package forex.programs.rates

import java.time.{ Instant, ZoneOffset }
import java.time.temporal.ChronoUnit

import scala.concurrent.duration._

import cats.Applicative
import cats.data.NonEmptyList
import cats.effect.{ Clock, IO }
import cats.effect.unsafe.implicits.global
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error
import forex.services.RatesService
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class GetRateProgramSpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private val now    = Instant.now.truncatedTo(ChronoUnit.MILLIS)
  private val maxAge = 5.minutes

  private implicit val fixedClock: Clock[IO] = new Clock[IO] {
    override def applicative: Applicative[IO]  = Applicative[IO]
    override def realTime: IO[FiniteDuration]  = IO.pure(now.toEpochMilli.millis)
    override def monotonic: IO[FiniteDuration] =
      IO.raiseError(new IllegalStateException("the real time must be read"))
  }

  private val eurGbp = Rate.Pair.of(Currency.EUR, Currency.GBP).get

  private def rateFor(pair: Rate.Pair, age: FiniteDuration): Rate =
    Rate(pair, Price(BigDecimal("0.85")), Timestamp(now.minusMillis(age.toMillis).atOffset(ZoneOffset.UTC)))

  private def serviceWithRatesAged(age: FiniteDuration): RatesService[IO] = new RatesService[IO] {
    override def get(pair: Rate.Pair): IO[Option[Rate]]   = IO.pure(Some(rateFor(pair, age)))
    override def put(rates: NonEmptyList[Rate]): IO[Unit] = IO.unit
  }

  private val emptyService = new RatesService[IO] {
    override def get(pair: Rate.Pair): IO[Option[Rate]]   = IO.pure(None)
    override def put(rates: NonEmptyList[Rate]): IO[Unit] = IO.unit
  }

  private def getEurGbp(service: RatesService[IO]): Either[Error, Rate] =
    GetRateProgram[IO](service, maxAge).get(GetRatesRequest(eurGbp)).unsafeRunSync()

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
