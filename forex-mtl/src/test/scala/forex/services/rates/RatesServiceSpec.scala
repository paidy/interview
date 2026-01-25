package forex.services.rates

import cats.effect.{IO, Timer}
import forex.domain._
import forex.services.rates.cache.InMemoryRateCache
import forex.services.rates.errors.Error
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.time.OffsetDateTime
import scala.concurrent.ExecutionContext
import scala.concurrent.duration._

class RatesServiceSpec extends AnyWordSpec with Matchers {

  implicit val timer: Timer[IO] =
    IO.timer(ExecutionContext.global)

  "RatesService" should {

    "return cached rate for repeated requests" in {
      val pair = Rate.Pair(Currency.USD, Currency.JPY)
      val rate = Rate(pair, Price(BigDecimal(100)), Timestamp(OffsetDateTime.now))

      val dummyOneFrame = new Algebra[IO] {
        override def get(p: Rate.Pair): IO[Either[Error, Rate]] =
          IO.pure(Right(rate))
      }

      val cache = new InMemoryRateCache[IO](5.minutes)
      val service = RatesServices.live(dummyOneFrame, cache)

      val result = for {
        first  <- service.get(pair)
        second <- service.get(pair)
      } yield (first, second)

      val (r1, r2) = result.unsafeRunSync()

      r1 shouldBe Right(rate)
      r2 shouldBe Right(rate)
    }

    "fetch new rate after cache TTL expires" in {
      val pair = Rate.Pair(Currency.USD, Currency.EUR)

      @volatile var callCount = 0

      val dummyOneFrame = new Algebra[IO] {
        override def get(p: Rate.Pair): IO[Either[Error, Rate]] = IO {
          callCount += 1
          Right(
            Rate(
              pair,
              Price(BigDecimal(callCount * 10)),
              Timestamp(OffsetDateTime.now)
            )
          )
        }
      }

      val cache = new InMemoryRateCache[IO](1.second)
      val service = RatesServices.live(dummyOneFrame, cache)

      val result = for {
        first  <- service.get(pair)
        _      <- IO.sleep(2.seconds)
        second <- service.get(pair)
      } yield (first, second)

       result.unsafeRunSync()

      callCount shouldBe 2
    }

    "return error when OneFrame fails" in {
      val pair = Rate.Pair(Currency.AUD, Currency.CAD)

      val dummyOneFrame = new Algebra[IO] {
        override def get(p: Rate.Pair): IO[Either[Error, Rate]] =
          IO.pure(Left(Error.OneFrameLookupFailed("OneFrame down")))
      }

      val cache = new InMemoryRateCache[IO](5.minutes)
      val service = RatesServices.live(dummyOneFrame, cache)

      val result = service.get(pair).unsafeRunSync()

      result shouldBe Left(Error.OneFrameLookupFailed("OneFrame down"))
    }
  }
}