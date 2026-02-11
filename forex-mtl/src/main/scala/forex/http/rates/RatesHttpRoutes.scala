package forex.http
package rates

import cats.data.Validated.Valid
import cats.effect.Sync
import cats.syntax.flatMap._
import forex.programs.RatesProgram
import forex.programs.rates.{ Protocol => RatesProgramProtocol }
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Sync](rates: RatesProgram[F]) extends Http4sDsl[F] {

  import Converters._, QueryParams._, Protocol._

  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? FromQueryParam(from) +& ToQueryParam(to) =>
      ErrorHandler.getRates {
        (from, to) match {
          case (Valid(f), Valid(t)) =>
            rates.get(RatesProgramProtocol.GetRatesRequest(f, t))
              .flatMap(Sync[F].fromEither(_))
              .flatMap(rate => Ok(rate.asGetApiResponse))
          case _ =>
            Sync[F].raiseError(new IllegalArgumentException(s"Invalid input"))
        }
      }
  }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )

}
