package forex.services.rates.interpreters

import cats.effect.Sync
import cats.implicits.toFunctorOps
import forex.config.RateServiceConfig
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.rates.Algebra
import forex.services.rates.errors._
import forex.services.rates.interpreters.models.OneFrameRate
import org.http4s._
import org.http4s.circe.jsonOf
import org.http4s.client.Client
import org.typelevel.ci.CIString

import java.time.OffsetDateTime

class OneFrameLive[F[_]: Sync](client: Client[F], config: RateServiceConfig) extends Algebra[F] {

  private val baseUri: Uri     = Uri.unsafeFromString(s"http://${config.host}:${config.port}/rates")
  private val headers: Headers = Headers.apply(Header.Raw(CIString("token"), config.token))

  override def get(pair: Rate.Pair): F[Error Either Rate] = {

    val pairString = s"${pair.from.toString}${pair.to.toString}"
    val queryUri   = baseUri.withQueryParam("pair", pairString)

    val request = Request[F](
      method = Method.GET,
      uri = queryUri,
      headers = headers
    )

    implicit val listDecoder: EntityDecoder[F, List[OneFrameRate]] = jsonOf[F, List[OneFrameRate]]

    client.run(request).use { response: Response[F] =>
      response.as[List[OneFrameRate]].map { rates: List[OneFrameRate] =>
        rates.headOption match {
          case None => Left(Error.OneFrameLookupFailed(s"No rate returned for $pairString"))
          case Some(r: OneFrameRate) =>
            Right(
              Rate(
                Rate.Pair(Currency.fromString(r.from), Currency.fromString(r.to)),
                Price(r.price),
                Timestamp(OffsetDateTime.parse(r.timeStamp))
              )
            )
        }

      }
    }

  }

}
