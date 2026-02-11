package forex.programs.rates

import cats.Monad
import cats.syntax.either._
import cats.syntax.flatMap._
import cats.syntax.functor._
import errors._
import forex.domain._
import forex.services.RatesService
import forex.services.cache.RatesCache

class Program[F[_]: Monad](
    ratesService: RatesService[F],
    cache: RatesCache[F]
) extends Algebra[F] {

  override def get(request: Protocol.GetRatesRequest): F[Error Either Rate] = {
    val pair = Rate.Pair(request.from, request.to)
    for {
      cached <- cache.get(pair)
      result <- cached match {
                  case Some(rate) => Monad[F].pure(rate.asRight[Error])
                  case None       => refresh(pair)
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
                    Monad[F].pure(Error.RateLookupFailed(err.msg).asLeft[Rate])
                }
    } yield out
}

object Program {
  def apply[F[_]: Monad](
      ratesService: RatesService[F],
      cache: RatesCache[F]
  ): Algebra[F] = new Program[F](ratesService, cache)
}
