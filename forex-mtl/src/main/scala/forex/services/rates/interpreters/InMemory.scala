package forex.services.rates.interpreters

import cats.Functor
import cats.data.NonEmptyList
import cats.effect.Ref
import cats.syntax.functor._
import forex.domain.Rate
import forex.services.rates.RatesCacheAlgebra

class InMemory[F[_]: Functor](ref: Ref[F, Map[Rate.Pair, Rate]]) extends RatesCacheAlgebra[F] {

  override def get(pair: Rate.Pair): F[Option[Rate]] =
    ref.get.map(_.get(pair))

  override def put(rates: NonEmptyList[Rate]): F[Unit] =
    ref.set(rates.toList.map(rate => rate.pair -> rate).toMap)

}
