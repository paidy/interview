package forex.http
package rates

import cats.{ Defer, Monad }
import cats.data.ValidatedNel
import cats.syntax.apply._
import cats.syntax.either._
import cats.syntax.flatMap._
import cats.syntax.show._
import cats.syntax.validated._
import forex.domain.{ Currency, Rate }
import forex.programs.RatesProgram
import forex.programs.rates.errors.Error
import forex.programs.rates.Protocol.GetRatesRequest
import org.http4s.{ HttpRoutes, ParseFailure }
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router

class RatesHttpRoutes[F[_]: Defer: Monad](rates: RatesProgram[F]) extends Http4sDsl[F] {

  import Converters._, QueryParams._, Protocol._

  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? FromQueryParam(from) +& ToQueryParam(to) =>
      parseRequest(from, to) match {
        case Left(message)  => BadRequest(ErrorResponse(message))
        case Right(request) =>
          rates.get(request).flatMap {
            case Right(rate) => Ok(rate.asGetApiResponse)
            case Left(error) => ServiceUnavailable(ErrorResponse(programErrorMessage(error)))
          }
      }
  }

  private val supportedCurrencies = Currency.values.map(_.show).mkString(", ")

  private def parseRequest(
      from: Option[ValidatedNel[ParseFailure, Currency]],
      to: Option[ValidatedNel[ParseFailure, Currency]]
  ): Either[String, GetRatesRequest] =
    (required("from", from), required("to", to)).tupled.toEither
      .leftMap(_.toList.mkString("; "))
      .flatMap {
        case (fromCurrency, toCurrency) =>
          Rate.Pair.of(fromCurrency, toCurrency).map(GetRatesRequest(_)).toRight(sameCurrencyMessage(fromCurrency))
      }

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

  private def sameCurrencyMessage(currency: Currency): String =
    s"'from' and 'to' must be different currencies, got ${currency.show} for both"

  private def programErrorMessage(error: Error): String =
    error match {
      case Error.RateNotAvailableYet => "Rates are not available yet, please try again shortly"
      case Error.StaleRate(age)      => s"The latest rate is too old (${age.toSeconds} seconds), please try again later"
    }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )

}
