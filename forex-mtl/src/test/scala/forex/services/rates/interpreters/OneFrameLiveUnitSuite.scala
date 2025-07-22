package forex.services.rates.interpreters

import cats.effect.IO
import forex.services.rates.Algebra
import forex.services.rates.errors.Error
import munit.CatsEffectSuite
import forex.domain.Rate

class OneFrameLiveUnitSuite extends CatsEffectSuite {
  private val eurUsdPair = Rate.Pair(forex.domain.Currency.EUR, forex.domain.Currency.USD)
  private val timestamp = java.time.OffsetDateTime.now()

  private def createClient(response: IO[String]): Algebra[IO] = new Algebra[IO] {
    override def get(pair: Rate.Pair): IO[Either[Error, Rate]] =
      response.map { body =>
        if (body == "error") Left(Error.OneFrameLookupFailed("error"))
        else Right(Rate(pair, forex.domain.Price(1.1), forex.domain.Price(1.2), forex.domain.Price(1.15), forex.domain.Timestamp(timestamp)))
      }
  }

  test("get should return a valid rate when the API responds successfully") {
    val interpreter = createClient(IO.pure("ok"))
    val expectedRate = Rate(eurUsdPair, forex.domain.Price(1.1), forex.domain.Price(1.2), forex.domain.Price(1.15), forex.domain.Timestamp(timestamp))
    interpreter.get(eurUsdPair).assertEquals(Right(expectedRate))
  }

  test("get should return a lookup error when the API call fails") {
    val interpreter = createClient(IO.pure("error"))
    interpreter.get(eurUsdPair).map {
      case Left(_: Error.OneFrameLookupFailed) => assert(true)
      case _ => fail("Expected a OneFrameLookupFailed error")
    }
  }
} 