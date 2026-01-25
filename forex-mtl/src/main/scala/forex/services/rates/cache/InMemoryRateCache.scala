package forex.services.rates.cache

import cats.effect.Sync
import cats.effect.concurrent.Ref
import cats.syntax.functor._
import forex.domain.Rate

import java.time.Instant
import scala.concurrent.duration._

class InMemoryRateCache[F[_]: Sync](
                                     ttl: FiniteDuration
                                   ) extends RateCache[F] {

  private case class CachedRate(
                                 rate: Rate,
                                 fetchedAt: Instant
                               )

  private val state: Ref[F, Map[Rate.Pair, CachedRate]] =
    Ref.unsafe(Map.empty)

  override def get(pair: Rate.Pair): F[Option[Rate]] =
    state.get.map { cache =>
      cache.get(pair).filter(isFresh).map(_.rate)
    }

  override def put(rate: Rate): F[Unit] =
    state.update { cache =>
      cache.updated(
        rate.pair,
        CachedRate(rate, Instant.now())
      )
    }

  private def isFresh(cached: CachedRate): Boolean = {
    val expiryTime = cached.fetchedAt.plusSeconds(ttl.toSeconds)
    Instant.now().isBefore(expiryTime)
  }
}
