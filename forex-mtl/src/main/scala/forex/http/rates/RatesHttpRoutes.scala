package forex.http
package rates

import cats.data.ValidatedNel
import cats.effect.Sync
import cats.syntax.apply._
import cats.syntax.flatMap._
import cats.syntax.show._
import cats.syntax.validated._
import forex.domain.Currency
import forex.programs.RatesProgram
import forex.programs.rates.Protocol.GetRatesRequest
import org.http4s.{ HttpRoutes, ParseFailure }
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Sync](rates: RatesProgram[F]) extends Http4sDsl[F] {

  import Converters._, QueryParams._, Protocol._

  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? FromQueryParam(from) +& ToQueryParam(to) =>
      (required("from", from), required("to", to)).mapN(GetRatesRequest.apply).fold(
        errors => BadRequest(ErrorResponse(errors.toList.mkString("; "))),
        request =>
          rates.get(request).flatMap(Sync[F].fromEither).flatMap { rate =>
            Ok(rate.asGetApiResponse)
          }
      )
  }

  private val supportedCurrencies = Currency.values.map(_.show).mkString(", ")

  private def required(
      name: String,
      param: Option[ValidatedNel[ParseFailure, Currency]]
  ): ValidatedNel[String, Currency] =
    param match {
      case None            => s"Missing query parameter '$name'".invalidNel
      case Some(validated) =>
        validated.leftMap(_.map { failure =>
          s"${failure.sanitized} for query parameter '$name', supported currencies: $supportedCurrencies"
        })
    }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )

}
