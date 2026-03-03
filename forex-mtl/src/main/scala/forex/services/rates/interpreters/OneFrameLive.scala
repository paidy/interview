package forex.services.rates.interpreters

import cats.effect.Sync
import cats.implicits.{ catsSyntaxApplicativeError, toFunctorOps }
import forex.config.RateServiceConfig
import forex.domain.{ Price, Rate, Timestamp }
import forex.services.rates.Algebra
import forex.services.rates.errors._
import forex.services.rates.interpreters.models.{ OneFrameError, OneFrameRate }
import io.circe.parser.decode
import org.http4s._
import org.http4s.client.Client
import org.typelevel.ci.CIString

import java.time.OffsetDateTime

class OneFrameLive[F[_]: Sync](client: Client[F], config: RateServiceConfig) extends Algebra[F] {

  private val baseUri: Uri     = Uri.unsafeFromString(s"http://${config.host}:${config.port}/rates")
  private val headers: Headers = Headers.apply(Header.Raw(CIString("token"), config.token))

  override def get(pair: Rate.Pair): F[Error Either Rate] = {

    val pairString = s"${pair.from}${pair.to}"
    val queryUri   = baseUri.withQueryParam("pair", pairString)

    val request = Request[F](
      method = Method.GET,
      uri = queryUri,
      headers = headers
    )

    client
      .run(request)
      .use { response: Response[F] =>
        response.bodyText.compile.string.map[Either[Error, Rate]] { body =>
          decode[List[OneFrameRate]](body) match {

            case Right(rates: List[OneFrameRate]) =>
              rates.headOption match {
                case None => Left(Error.OneFrameLookupFailed(s"No rate returned for $pairString"))
                case Some(rate: OneFrameRate) =>
                  Right(
                    Rate(
                      pair = Rate.Pair(pair.from, pair.to),
                      price = Price(rate.price),
                      timestamp = Timestamp(OffsetDateTime.parse(rate.timeStamp))
                    )
                  )
              }

            case Left(_) =>
              decode[OneFrameError](body) match {

                case Right(OneFrameError("Forbidden")) =>
                  Left(Error.OneFrameLookupFailed("Service token invalid"))

                case Right(OneFrameError("Quota reached")) =>
                  Left(Error.OneFrameServiceUnavailable("Rate service temporarily unavailable, try again later"))

                case Right(OneFrameError(_)) =>
                  Left(Error.OneFrameLookupFailed("Unexpected error from rate service"))

                case Left(_) => Left(Error.OneFrameLookupFailed("Unexpected response from rate service"))
              }
          }
        }
      }
      .handleErrorWith { _ =>
        Sync[F].pure(Left(Error.OneFrameServiceUnavailable("Rate service unavailable")))
      }

  }

}
