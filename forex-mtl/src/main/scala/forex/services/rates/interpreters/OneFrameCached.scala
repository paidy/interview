package forex.services.rates.interpreters

import cats.effect.Sync
import cats.syntax.all._
import forex.domain.Rate
import forex.services.rates.Algebra
import forex.services.rates.errors.Error
import forex.config.OneFrameConfig

import scala.collection.concurrent.TrieMap

/**
 * A cached interpreter for the rates service.
 *
 * This implementation uses a simple in-memory cache with a configurable TTL
 * to reduce the number of calls to the underlying service. It is a decorator
 * around another `Algebra[F]` instance.
 *
 * @param underlying The real rates service to call on a cache miss.
 * @param config The application configuration, used for the cache TTL.
 */
class OneFrameCached[F[_]: Sync](underlying: Algebra[F], config: OneFrameConfig) extends Algebra[F] {
  // Cache: Pair -> (Rate, fetchTimeMillis)
  private val cache = TrieMap.empty[Rate.Pair, (Rate, Long)]
  private val ttlMillis: Long = config.cacheTtl.toMillis

  override def get(pair: Rate.Pair): F[Either[Error, Rate]] = {
    val now = System.currentTimeMillis()
    cache.get(pair) match {
      case Some((rate, timestamp)) if (now - timestamp) < ttlMillis =>
        // Optional: for debugging cache hits
        // Sync[F].delay(println(s"[CACHE HIT] $pair")) *> Sync[F].pure(Right(rate))
        Sync[F].pure(Right(rate))
      case _ =>
        // Optional: for debugging cache misses
        // Sync[F].delay(println(s"[CACHE MISS] $pair")) *>
        underlying.get(pair).map { result =>
          result.foreach(rate => cache.put(pair, (rate, now)))
          result
        }
    }
  }

  def getMany(pairs: List[Rate.Pair]): F[List[Either[Error, Rate]]] =
    pairs.traverse(get)
} 