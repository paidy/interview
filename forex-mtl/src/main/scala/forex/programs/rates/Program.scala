package forex.programs.rates

import cats.effect.Concurrent
import cats.effect.concurrent.Semaphore
import cats.syntax.either._
import cats.syntax.flatMap._
import cats.syntax.functor._
import errors._
import forex.domain._
import forex.services.RatesService
import forex.services.cache.RatesCache
import org.slf4j.LoggerFactory

class Program[F[_]: Concurrent](
    ratesService: RatesService[F],
    cache: RatesCache[F],
    lock: Semaphore[F]
) extends Algebra[F] {

  private val logger = LoggerFactory.getLogger(getClass)

  override def get(request: Protocol.GetRatesRequest): F[Error Either Rate] = {
    val pair = Rate.Pair(request.from, request.to)
    for {
      cached <- cache.get(pair)
      result <- cached match {
                  case Some(rate) => Concurrent[F].pure(rate.asRight[Error])
                  case None       => withLock(pair)
                }
    } yield result
  }

  private def withLock(pair: Rate.Pair): F[Error Either Rate] =
    lock.withPermit {
      for {
        cached <- cache.get(pair) // double-check after acquiring lock
        result <- cached match {
                    case Some(rate) =>
                      logger.debug(s"Cache hit after lock for ${pair.from.code}/${pair.to.code}")
                      Concurrent[F].pure(rate.asRight[Error])
                    case None =>
                      logger.info(s"Cache miss for ${pair.from.code}/${pair.to.code}, refreshing")
                      refresh(pair)
                  }
      } yield result
    }

  private def refresh(pair: Rate.Pair): F[Error Either Rate] =
    for {
      currentKeys  <- cache.keys
      pairsToFetch  = if (currentKeys.isEmpty)
                        (Rate.seedPairs.toSet + pair).toList
                      else
                        (currentKeys + pair).toList
      result <- ratesService.get(pairsToFetch)
      out    <- result match {
                  case Right(fetched) =>
                    cache.put(fetched).map { _ =>
                      fetched.get(pair)
                        .toRight(Error.RateLookupFailed(s"Pair not in response: ${pair.from.code}${pair.to.code}"))
                    }
                  case Left(err) =>
                    logger.error(s"Refresh failed: ${err.msg}")
                    Concurrent[F].pure(Error.RateLookupFailed(err.msg).asLeft[Rate])
                }
    } yield out
}

object Program {
  def apply[F[_]: Concurrent](
      ratesService: RatesService[F],
      cache: RatesCache[F]
  ): F[Algebra[F]] =
    Semaphore[F](1).map { lock =>
      new Program[F](ratesService, cache, lock)
    }
}
