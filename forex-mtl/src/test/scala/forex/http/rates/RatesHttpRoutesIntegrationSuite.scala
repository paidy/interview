package forex.http.rates

import cats.effect.IO
import forex.domain.Currency.{EUR, USD, JPY}
import forex.domain.{Price, Rate, Timestamp}
import forex.programs.RatesProgram
import forex.programs.rates.errors.Error.RateLookupFailed
import forex.programs.rates.{Protocol => RatesProgramProtocol}
import munit.CatsEffectSuite
import org.http4s.circe.CirceEntityCodec._
import forex.http.rates.Protocol._
import java.time.OffsetDateTime
import org.http4s.Request
import org.http4s.Status
import org.http4s.implicits._

class RatesHttpRoutesIntegrationSuite extends CatsEffectSuite {

  private val rate1 = Rate(
    Rate.Pair(USD, JPY),
    Price(1.1),
    Price(1.2),
    Price(1.15),
    Timestamp(OffsetDateTime.now())
  )
  private val rate2 = Rate(
    Rate.Pair(EUR, USD),
    Price(2.1),
    Price(2.2),
    Price(2.15),
    Timestamp(OffsetDateTime.now())
  )

  private def createProgram(responses: Map[Rate.Pair, Either[RateLookupFailed, Rate]]): RatesProgram[IO] =
    new forex.programs.rates.Algebra[IO] {
      override def get(request: RatesProgramProtocol.GetRatesRequest): IO[Either[RateLookupFailed, Rate]] =
        IO.pure(responses.getOrElse(Rate.Pair(request.from, request.to), Left(RateLookupFailed("not found"))))
    }

  test("GET /rates with one pair should return 200 OK with a valid rate") {
    val program = createProgram(Map(rate1.pair -> Right(rate1)))
    val routes = new RatesHttpRoutes[IO](program).routes
    val request = Request[IO](uri = uri"/rates?pair=USDJPY")

    routes.run(request).value.flatMap {
      case Some(response) =>
        assertEquals(response.status, Status.Ok)
        response.as[List[GetApiResponse]].map { rates =>
          assertEquals(rates.length, 1)
          assertEquals(rates.head.from, USD)
          assertEquals(rates.head.to, JPY)
        }
      case None => IO.raiseError(new Exception("Route not found"))
    }
  }

  test("GET /rates with two pairs should return 200 OK with both rates") {
    val program = createProgram(Map(rate1.pair -> Right(rate1), rate2.pair -> Right(rate2)))
    val routes = new RatesHttpRoutes[IO](program).routes
    val request = Request[IO](uri = uri"/rates?pair=USDJPY&pair=EURUSD")

    routes.run(request).value.flatMap {
      case Some(response) =>
        assertEquals(response.status, Status.Ok)
        response.as[List[GetApiResponse]].map { rates =>
          assertEquals(rates.length, 2)
          assert(rates.exists(r => r.from == USD && r.to == JPY))
          assert(rates.exists(r => r.from == EUR && r.to == USD))
        }
      case None => IO.raiseError(new Exception("Route not found"))
    }
  }

  test("GET /rates with invalid pair should return 400 BadRequest") {
    val program = createProgram(Map.empty)
    val routes = new RatesHttpRoutes[IO](program).routes
    val request = Request[IO](uri = uri"/rates?pair=INVALID")

    routes.run(request).value.map {
      case Some(response) => assertEquals(response.status, Status.BadRequest)
      case None           => fail("Route not found")
    }
  }
} 