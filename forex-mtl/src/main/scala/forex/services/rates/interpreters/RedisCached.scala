package forex.services.rates.interpreters

import cats.effect.Sync
import cats.syntax.all._
import forex.services.rates.{Algebra, errors}
import forex.domain._
import io.circe.parser._
import io.circe.syntax._
import io.circe.generic.auto._
import redis.clients.jedis.JedisPool


class RedisCached[F[_]: Sync](
    underlying: Algebra[F],
    jedisPool: JedisPool,
    ttlSeconds: Long = 300L
) extends Algebra[F] {

  private def key(pair: Rate.Pair): String =
    s"rate:${pair.from.toString}${pair.to.toString}".toUpperCase

  override def get(pair: Rate.Pair): F[errors.CustomError Either Rate] = {
    val k = key(pair)

    // Helper: get value from Redis inside blocking
    def getFromRedis: F[Option[String]] =
      Sync[F].delay {
        val jedis = jedisPool.getResource
        try Option(jedis.get(k))
        finally jedis.close()
      }

    // Helper: set value in Redis inside blocking
    def setToRedis(value: String): F[Unit] =
      Sync[F].delay {
        val jedis = jedisPool.getResource
        try {
          jedis.setex(k, ttlSeconds.toInt, value)
          ()
        } finally jedis.close()
      }

    getFromRedis.flatMap {
      case Some(raw) =>
        // try parse cached JSON
        Sync[F]
          .fromEither(parse(raw).flatMap(_.as[Rate]).leftMap(err => new Exception(err.getMessage)))
          .map(_.asRight[errors.CustomError])
          .handleErrorWith { _ =>
            // if parse fails, fallback to underlying
            underlying.get(pair).flatMap {
              case Right(r) =>
                setToRedis(r.asJson.noSpaces) *> Sync[F].pure(Right(r))
              case Left(e) =>
                Sync[F].pure(Left(e))
            }
          }

      case None =>
        for {
          res <- underlying.get(pair)
          out <- res match {
                  case Right(r) =>
                    setToRedis(r.asJson.noSpaces) *> Sync[F].pure(Right(r))
                  case Left(e) =>
                    Sync[F].pure(Left(e))
                }
        } yield out
    }
  }
}
