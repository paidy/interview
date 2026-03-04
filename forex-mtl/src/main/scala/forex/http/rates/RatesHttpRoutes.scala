package forex.http
package rates

import cats.data.Validated.{ Invalid, Valid }
import cats.effect.Sync
import cats.syntax.flatMap._
import forex.domain.{ Price, Timestamp }
import forex.programs.RatesProgram
import forex.programs.rates.errors.{ Error => ProgramError }
import forex.programs.rates.{ Protocol => RatesProgramProtocol }
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Sync](ratesProgram: RatesProgram[F]) extends Http4sDsl[F] {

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
          /**
           *  Considering (from == to) as a valid user input and returning back a hardcoded 1.00 conversion rate.
           */
          if (validFrom == validTo)
            Ok(GetApiResponse(validFrom, validTo, Price(BigDecimal(1.00)), Timestamp.now))
          else
            ratesProgram
              .get(RatesProgramProtocol.GetRatesRequest(validFrom, validTo))
              .flatMap {
                case Right(rate)                                    => Ok(rate.asGetApiResponse)
                case Left(ProgramError.RateServiceUnavailable(msg)) => BadGateway(ApiError(msg))
                case Left(ProgramError.RateLookupFailed(msg))       => InternalServerError(ApiError(msg))
              }
      }
  }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )

}
