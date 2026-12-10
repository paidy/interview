package forex.programs.rates

import java.time.{ Instant, ZoneOffset }
import java.time.temporal.ChronoUnit

import scala.concurrent.duration._

import cats.Applicative
import cats.data.NonEmptyList
import cats.effect.{ Clock, IO }
import cats.effect.unsafe.implicits.global
import forex.domain.{ Price, Rate, SamplePairs, Timestamp }
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error
import forex.services.rates.RatesCacheAlgebra

trait GetRateProgramFixture extends SamplePairs {

  protected val now    = Instant.now.truncatedTo(ChronoUnit.MILLIS)
  protected val maxAge = 5.minutes

  protected implicit val fixedClock: Clock[IO] = new Clock[IO] {
    override def applicative: Applicative[IO]  = Applicative[IO]
    override def realTime: IO[FiniteDuration]  = IO.pure(now.toEpochMilli.millis)
    override def monotonic: IO[FiniteDuration] =
      IO.raiseError(new IllegalStateException("the real time must be read"))
  }

  protected def rateFor(pair: Rate.Pair, age: FiniteDuration): Rate =
    Rate(pair, Price(BigDecimal("0.85")), Timestamp(now.minusMillis(age.toMillis).atOffset(ZoneOffset.UTC)))

  protected def serviceWithRatesAged(age: FiniteDuration): RatesCacheAlgebra[IO] = new RatesCacheAlgebra[IO] {
    override def get(pair: Rate.Pair): IO[Option[Rate]]   = IO.pure(Some(rateFor(pair, age)))
    override def put(rates: NonEmptyList[Rate]): IO[Unit] = IO.unit
  }

  protected val emptyService = new RatesCacheAlgebra[IO] {
    override def get(pair: Rate.Pair): IO[Option[Rate]]   = IO.pure(None)
    override def put(rates: NonEmptyList[Rate]): IO[Unit] = IO.unit
  }

  protected def getEurGbp(service: RatesCacheAlgebra[IO]): Either[Error, Rate] =
    GetRateProgram[IO](service, maxAge).get(GetRatesRequest(eurGbp)).unsafeRunSync()

}
