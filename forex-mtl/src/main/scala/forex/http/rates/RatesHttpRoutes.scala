package forex.http
package rates

import cats.effect.Sync
import forex.programs.RatesProgram
import forex.programs.rates.{ Protocol => RatesProgramProtocol }
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Sync](rates: RatesProgram[F]) extends Http4sDsl[F] {

  import cats.syntax.flatMap._
  import Converters._
  import QueryParams._
  import Protocol._
  import forex.programs.rates.errors.Error

  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? FromQueryParam(from) +& ToQueryParam(to) =>
      rates.get(RatesProgramProtocol.GetRatesRequest(from, to)).flatMap {
        case Right(rate) =>
          Ok(rate.asGetApiResponse)

        case Left(err) =>
          err match {
            case Error.RateLookupFailed(msg) =>
              ServiceUnavailable(msg)

            case Error.RateNotFound(msg) =>
              NotFound(msg)

            case Error.InvalidCurrency(msg) =>
              BadRequest(msg)
          }
      }
  }

  val routes: HttpRoutes[F] =
    Router(prefixPath -> httpRoutes)
}

