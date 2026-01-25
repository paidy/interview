package forex.services.rates.interpreters

import cats.effect.Sync
import cats.syntax.functor._
import cats.syntax.applicativeError._
import forex.domain._
import forex.services.rates.Algebra
import forex.services.rates.errors.Error
import forex.http.rates.Protocol._
import io.circe.Decoder
import io.circe.parser.parse
import org.http4s._
import org.http4s.client.Client
import org.typelevel.ci.CIString

import java.time.OffsetDateTime

class OneFrameLive[F[_]](
                          client: Client[F],
                          baseUri: Uri,
                          token: String
                        )(implicit F: Sync[F]) extends Algebra[F] {

  // Model matching One-Frame API response
  private case class OneFrameRate(
                                   from: Currency,
                                   to: Currency,
                                   price: BigDecimal,
                                   time_stamp: OffsetDateTime
                                 )

  // Circe decoder for OneFrameRate
  private implicit val oneFrameRateDecoder: Decoder[OneFrameRate] =
    Decoder.forProduct4(
      "from",
      "to",
      "price",
      "time_stamp"
    )(OneFrameRate.apply)

  override def get(pair: Rate.Pair): F[Either[Error, Rate]] = {

    val request =
      Request[F](
        Method.GET,
        baseUri.withPath(Uri.Path.unsafeFromString("/rates"))
          .withQueryParam("pair", s"${pair.from}${pair.to}")
      ).putHeaders(
        Header.Raw(CIString("token"), token)
      )

    client.expect[String](request).map { body =>
      val result: Either[Error, Rate] = parse(body) match {
        case Right(json) =>
          json.asArray.flatMap(_.headOption) match {
            case Some(rateJson) =>
              rateJson.as[OneFrameRate] match {
                case Right(rate: OneFrameRate) =>
                  Right(
                    Rate(
                      pair,
                      Price(rate.price),
                      Timestamp(rate.time_stamp)
                    )
                  )
                case Left(err: io.circe.Error) =>
                  Left(Error.OneFrameLookupFailed(err.getMessage))
              }

            case None =>
              Left(Error.OneFrameLookupFailed("Rate not found"))
          }

        case Left(err: io.circe.Error) =>
          Left(Error.OneFrameLookupFailed(err.getMessage))
      }
      result
    }.handleError { (err: Throwable) =>
      Left(Error.OneFrameLookupFailed(err.getMessage))
    }
  }
}