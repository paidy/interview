package forex.http
package rates

import cats.data.Validated.{ Invalid, Valid }
import cats.effect.Sync
import cats.syntax.flatMap._
import forex.domain.{ Price, Timestamp }
import forex.programs.RatesProgram
import forex.programs.rates.{ Protocol => RatesProgramProtocol }
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Sync](rates: RatesProgram[F]) extends Http4sDsl[F] {

  import Converters._
  import Protocol._
  import QueryParams._

  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? FromQueryParam(from) +& ToQueryParam(to) =>
      (from, to) match {

        case (None, _)                           => BadRequest(ApiError("Missing required query parameter: from"))
        case (Some(Invalid(fromParseErrors)), _) => BadRequest(ApiError(s"[from] ${fromParseErrors.head.sanitized}"))

        case (_, None)                         => BadRequest(ApiError("Missing required query parameter: to"))
        case (_, Some(Invalid(toParseErrors))) => BadRequest(ApiError(s"[to] ${toParseErrors.head.sanitized}"))

        case (Some(Valid(validFrom)), Some(Valid(validTo))) =>
          if (validFrom == validTo)
            Ok(GetApiResponse(validFrom, validTo, Price(BigDecimal(1.00)), Timestamp.now))
          else
            rates.get(RatesProgramProtocol.GetRatesRequest(validFrom, validTo)).flatMap(Sync[F].fromEither).flatMap {
              rate =>
                Ok(rate.asGetApiResponse)
            }
      }

  }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )

}
