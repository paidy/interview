package forex.services.rates.cache

import forex.domain.Rate

trait RateCache[F[_]] {
  def get(pair: Rate.Pair): F[Option[Rate]]
  def put(rate: Rate): F[Unit]
}
