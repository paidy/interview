package forex.http.rates

import cats.effect.Sync
import cats.syntax.traverse._
import cats.syntax.flatMap._
import forex.domain.Rate
import forex.http.rates.QueryParams._
import forex.http.rates.Converters._
import forex.programs.RatesProgram
import org.http4s.HttpRoutes
import org.http4s.dsl.Http4sDsl
import org.http4s.server.Router
import org.http4s.QueryParamDecoder
import org.http4s.QueryParameterValue
import cats.data.Validated
import org.http4s.circe.CirceEntityEncoder._

class RatesHttpRoutes[F[_]: Sync](rates: RatesProgram[F]) extends Http4sDsl[F] {
  private[http] val prefixPath = "/rates"

  private val httpRoutes: HttpRoutes[F] = HttpRoutes.of[F] {
    case GET -> Root :? PairMatcher(pairsValidated) =>
      pairsValidated match {
        case Validated.Valid(pairs) if pairs.nonEmpty =>
          val decodedPairs = pairs.flatMap { p =>
            QueryParamDecoder[Rate.Pair].decode(QueryParameterValue(p)).toOption.map(List(_)).getOrElse(Nil)
          }
          decodedPairs match {
            case Nil => BadRequest("No valid pairs provided")
            case validPairs =>
              validPairs.traverse { pair =>
                rates.get(forex.programs.rates.Protocol.GetRatesRequest(pair.from, pair.to))
              }.flatMap { results =>
                Ok(results.collect { case Right(rate) => rate.asGetApiResponse })
              }
          }
        case Validated.Valid(_) =>
          BadRequest("No pairs provided")
        case Validated.Invalid(errors) =>
          BadRequest("Invalid pair parameter(s): " + errors.toList.map(_.sanitized).mkString(", "))
      }
  }

  val routes: HttpRoutes[F] = Router(
    prefixPath -> httpRoutes
  )
}
