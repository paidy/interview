package forex.http.rates

import forex.domain.Rate
import org.http4s.dsl.impl.OptionalMultiQueryParamDecoderMatcher
import org.http4s.QueryParamDecoder
import org.http4s.ParseFailure
import cats.syntax.either._

object QueryParams {
  object PairMatcher extends OptionalMultiQueryParamDecoderMatcher[String]("pair")

  implicit val ratePairQueryParamDecoder: QueryParamDecoder[Rate.Pair] =
    QueryParamDecoder[String].emap { s =>
      if (s.length == 6) {
        val from = s.substring(0, 3)
        val to = s.substring(3, 6)
        Either.catchNonFatal(Rate.Pair(forex.domain.Currency.fromString(from), forex.domain.Currency.fromString(to)))
          .leftMap(_ => ParseFailure("Invalid pair", s"Could not parse pair: $s"))
      } else Left(ParseFailure("Invalid pair", s"Pair must be 6 characters: $s"))
    }
}
