package forex.services.cache

import cats.Monad
import cats.instances.list._
import cats.syntax.foldable._
import cats.syntax.functor._
import forex.domain._
import io.circe.{ Decoder, Encoder, HCursor, Json }
import io.circe.syntax._

class RatesCache[F[_]: Monad](cache: CacheClient[F]) {
  import RatesCache._

  def get(pair: Rate.Pair): F[Option[Rate]] =
    cache.get(pairToKey(pair)).map(_.flatMap(parseRate(pair, _)))

  def keys: F[Set[Rate.Pair]] =
    cache.keys.map(_.flatMap(keyToPair))

  def put(rates: Map[Rate.Pair, Rate], seconds: Long = 300): F[Unit] =
    rates.toList.traverse_ { case (pair, rate) =>
      cache.set(pairToKey(pair), rateToValue(rate), seconds)
    }
}

object RatesCache {
  def apply[F[_]: Monad](cache: CacheClient[F]): RatesCache[F] =
    new RatesCache[F](cache)

  private val keyPrefix = "rate:"

  private def pairToKey(pair: Rate.Pair): String =
    s"$keyPrefix${pair.from.code}:${pair.to.code}"

  private def keyToPair(key: String): Option[Rate.Pair] =
    key.stripPrefix(keyPrefix).split(":") match {
      case Array(from, to) => Some(Rate.Pair(Currency(from), Currency(to)))
      case _               => None
    }

  private case class RateValue(price: BigDecimal, timestamp: String)

  private implicit val rateValueEncoder: Encoder[RateValue] =
    (v: RateValue) => Json.obj("price" -> v.price.asJson, "timestamp" -> v.timestamp.asJson)

  private implicit val rateValueDecoder: Decoder[RateValue] =
    (c: HCursor) => for {
      price     <- c.downField("price").as[BigDecimal]
      timestamp <- c.downField("timestamp").as[String]
    } yield RateValue(price, timestamp)

  private def rateToValue(rate: Rate): String =
    RateValue(rate.price.value, rate.timestamp.value.toString).asJson.noSpaces

  private def parseRate(pair: Rate.Pair, value: String): Option[Rate] =
    io.circe.parser.decode[RateValue](value).toOption.map { rv =>
      Rate(pair, Price(rv.price), Timestamp(java.time.OffsetDateTime.parse(rv.timestamp)))
    }
}
