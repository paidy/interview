package forex.services.rates.interpreters

import cats.effect.Sync
import cats.syntax.applicativeError._
import cats.syntax.either._
import cats.syntax.functor._
import forex.config.OneFrameConfig
import forex.domain._
import forex.services.rates.Algebra
import forex.services.rates.errors._
import io.circe.{ Decoder, HCursor }
import org.http4s.{ Header, Method, Query, Request, Uri }
import org.http4s.client.Client
import org.typelevel.ci.CIString

import java.time.OffsetDateTime
import org.slf4j.LoggerFactory

class OneFrameLive[F[_]: Sync](
    client: Client[F],
    config: OneFrameConfig
) extends Algebra[F] {
  import OneFrameLive._

  private val logger = LoggerFactory.getLogger(getClass)

  override def get(pairs: List[Rate.Pair]): F[Error Either Map[Rate.Pair, Rate]] = {
    val baseUri = Uri.unsafeFromString(s"http://${config.host}:${config.port}/rates")
    val query   = Query.fromPairs(pairs.map(p => "pair" -> s"${p.from.code}${p.to.code}"): _*)
    val uri     = baseUri.copy(query = query)
    val request = Request[F](Method.GET, uri).withHeaders(Header.Raw(CIString("token"), config.token))

    client.expect[String](request).attempt.map {
      case Right(body) =>
        io.circe.parser.decode[OneFrameError](body) match {
          case Right(err) =>
            logger.error(s"One-Frame returned error: ${err.error}")
            Error.OneFrameLookupFailed(err.error).asLeft[Map[Rate.Pair, Rate]]
          case Left(_) =>
            io.circe.parser.decode[List[OneFrameRate]](body) match {
              case Right(rates) =>
                logger.info(s"Fetched ${rates.size} rates from One-Frame")
                rates.map { r =>
                  val p = Rate.Pair(r.from, r.to)
                  p -> Rate(p, Price(r.price), Timestamp(r.timeStamp))
                }.toMap.asRight[Error]
              case Left(err) =>
                logger.error(s"Failed to parse One-Frame response: ${err.getMessage}")
                Error.OneFrameLookupFailed(s"Failed to parse response: ${err.getMessage}").asLeft[Map[Rate.Pair, Rate]]
            }
        }
      case Left(err) =>
        logger.error(s"One-Frame API call failed: ${err.getMessage}", err)
        Error.OneFrameLookupFailed(s"API call failed: ${err.getMessage}").asLeft[Map[Rate.Pair, Rate]]
    }
  }
}

object OneFrameLive {
  def apply[F[_]: Sync](client: Client[F], config: OneFrameConfig): Algebra[F] =
    new OneFrameLive[F](client, config)

  private[interpreters] case class OneFrameError(error: String)

  private[interpreters] implicit val oneFrameErrorDecoder: Decoder[OneFrameError] =
    Decoder.forProduct1("error")(OneFrameError.apply)

  private[interpreters] case class OneFrameRate(
      from: Currency,
      to: Currency,
      price: BigDecimal,
      timeStamp: OffsetDateTime
  )

  private[interpreters] implicit val currencyDecoder: Decoder[Currency] =
    Decoder.decodeString.emap(Currency.fromString)

  private[interpreters] implicit val oneFrameRateDecoder: Decoder[OneFrameRate] =
    (c: HCursor) =>
      for {
        from      <- c.downField("from").as[Currency]
        to        <- c.downField("to").as[Currency]
        price     <- c.downField("price").as[BigDecimal]
        timeStamp <- c.downField("time_stamp").as[String].map(OffsetDateTime.parse)
      } yield OneFrameRate(from, to, price, timeStamp)
}
