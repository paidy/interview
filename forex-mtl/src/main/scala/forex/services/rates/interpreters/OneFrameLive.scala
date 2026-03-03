package forex.services.rates.interpreters

import cats.effect.concurrent.Ref
import cats.effect.{ Sync, Timer }
import cats.implicits.{ catsSyntaxApplicativeError, toFunctorOps }
import cats.syntax.flatMap._
import forex.config.RateServiceConfig
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.rates.Algebra
import forex.services.rates.errors._
import forex.services.rates.interpreters.models.{ OneFrameError, OneFrameRate }
import io.circe.parser.decode
import org.http4s._
import org.http4s.client.Client
import org.typelevel.ci.CIString

import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

class OneFrameLive[F[_]: Sync: Timer](client: Client[F],
                                      config: RateServiceConfig,
                                      rateCache: Ref[F, Option[(Map[Rate.Pair, Rate], Long)]])
    extends Algebra[F] {

  private val baseUri: Uri     = Uri.unsafeFromString(s"http://${config.host}:${config.port}/rates")
  private val headers: Headers = Headers.apply(Header.Raw(CIString("token"), config.token))

  /**
    *  Setting TTL to be 4 mins
    *
    *  There will be maximum (60/4)*24 = 360 calls/day to the one-frame service.
    *  This solves both constraints of data freshness <5 min and calls < 1000/day to the upstream service.
    */
  private val TTL_MILLIS: Long = 4 * 60 * 1000L

  private val currencyPairList: List[String] = for {
    from <- Currency.allCurrencyList
    to <- Currency.allCurrencyList
    if from != to
  } yield s"$from$to"

  override def get(pair: Rate.Pair): F[Error Either Rate] =
    this.getCachedRateMap.map {

      case Right(ratesMap) =>
        ratesMap.get(pair).toRight(left = Error.OneFrameLookupFailed(s"No rate available for $pair"))

      case Left(err: Error) => Left(err)
    }

  private def getCachedRateMap: F[Error Either Map[Rate.Pair, Rate]] =
    for {
      now <- Timer[F].clock.realTime(TimeUnit.MILLISECONDS)
      cached <- rateCache.get
      result <- cached match {
                 case Some((ratesMap, lastFetchedAt)) if (now - lastFetchedAt) < this.TTL_MILLIS =>
                   Sync[F].pure(Right(ratesMap))
                 case _ => fetchFromOneFrameAndCache(now)
               }
    } yield result

  private def fetchFromOneFrameAndCache(now: Long): F[Error Either Map[Rate.Pair, Rate]] = {

    val queryUri = this.baseUri.withQueryParam("pair", this.currencyPairList)
    val request  = Request[F](method = Method.GET, uri = queryUri, headers = this.headers)

    client
      .run(request)
      .use { response =>
        response.bodyText.compile.string.map[Either[Error, Map[Rate.Pair, Rate]]] { body =>
          decode[List[OneFrameRate]](body) match {

            case Right(rateList: List[OneFrameRate]) =>
              val rateMap: Map[Rate.Pair, Rate] = rateList.flatMap { oneFrameRate =>
                for {
                  from <- Currency.fromString(oneFrameRate.from).toOption
                  to <- Currency.fromString(oneFrameRate.to).toOption
                } yield
                  Rate.Pair(from, to) -> Rate(
                    Rate.Pair(from, to),
                    Price(oneFrameRate.price),
                    Timestamp(OffsetDateTime.parse(oneFrameRate.timeStamp))
                  )
              }.toMap

              Right(rateMap)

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
      .flatMap {
        case Right(ratesMap) =>
          rateCache.set(Some((ratesMap, now))).as(Right(ratesMap))
        case left =>
          Sync[F].pure(left)
      }
  }
}

object OneFrameLive {
  def apply[F[_]: Sync: Timer](
      client: Client[F],
      config: RateServiceConfig
  ): F[Algebra[F]] =
    Ref
      .of[F, Option[(Map[Rate.Pair, Rate], Long)]](None)
      .map(new OneFrameLive(client, config, _))
}
