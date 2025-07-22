package forex.services.rates.interpreters

import cats.effect.Sync
import cats.syntax.all._
import forex.domain.{Price, Rate, Timestamp}
import forex.services.rates.Algebra
import forex.services.rates.errors._
import forex.config.OneFrameConfig
import org.http4s.client.Client
import org.http4s.{Request, Uri, Method, Header}
import org.typelevel.ci.CIString
import io.circe.Decoder
import io.circe.parser.decode
import java.time.OffsetDateTime

/**
 * Live interpreter for the One-Frame service.
 *
 * This implementation connects to the real One-Frame API to fetch
 * live exchange rates. It uses an http4s client for making HTTP requests
 * and Circe for decoding the JSON response.
 *
 * @param client The http4s client used to make API calls.
 * @param config The configuration for the One-Frame service, containing the URI and token.
 */
class OneFrameLive[F[_]: Sync](client: Client[F], config: OneFrameConfig) extends Algebra[F] {

  // Internal representation of the JSON response from the One-Frame API
  private case class OneFrameRate(
    from: String,
    to: String,
    bid: BigDecimal,
    ask: BigDecimal,
    price: BigDecimal,
    time_stamp: String
  )

  // Circe decoder for the OneFrameRate case class
  private implicit val OneFrameRateDecoder: Decoder[OneFrameRate] =
    Decoder.forProduct6("from", "to", "bid", "ask", "price", "time_stamp")(OneFrameRate.apply)

  override def get(pair: Rate.Pair): F[Error Either Rate] = {
    val result: F[Either[Error, Rate]] = (for {
      body  <- fetchRates(pair)
      rates <- decodeRates(body)
      rate  <- findRate(rates, pair)
      parsed <- parseRate(rate, pair)
    } yield Right(parsed): Either[Error, Rate]).handleError(e => Left(Error.OneFrameLookupFailed(e.getMessage)))

    result
  }

  private def fetchRates(pair: Rate.Pair): F[String] = {
    val uri = Uri.unsafeFromString(config.uri).withQueryParam("pair", showPair(pair))
    val req = Request[F](Method.GET, uri).putHeaders(Header.Raw(CIString("token"), config.token))
    client.run(req).use(_.as[String])
  }

  private def decodeRates(body: String): F[List[OneFrameRate]] =
    decode[List[OneFrameRate]](body).liftTo[F]

  private def findRate(rates: List[OneFrameRate], pair: Rate.Pair): F[OneFrameRate] =
    rates.find(r => r.from == pair.from.toString && r.to == pair.to.toString)
      .liftTo[F](new Throwable(s"No rate found for pair '${showPair(pair)}' in response"))

  private def parseRate(ofr: OneFrameRate, pair: Rate.Pair): F[Rate] =
    Sync[F].delay(
      Rate(
        pair,
        Price(ofr.bid),
        Price(ofr.ask),
        Price(ofr.price),
        Timestamp(OffsetDateTime.parse(ofr.time_stamp))
      )
    )

  private def showPair(pair: Rate.Pair): String =
    s"${pair.from}${pair.to}"
}