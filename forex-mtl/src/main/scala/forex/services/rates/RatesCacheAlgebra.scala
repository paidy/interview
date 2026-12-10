package forex.services.rates

import cats.data.NonEmptyList
import forex.domain.Rate

trait RatesCacheAlgebra[F[_]] {
  def get(pair: Rate.Pair): F[Option[Rate]]
  def put(rates: NonEmptyList[Rate]): F[Unit]
}
