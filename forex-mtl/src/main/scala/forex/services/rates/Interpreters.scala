package forex.services.rates

import cats.effect.{ Ref, Sync }
import cats.syntax.functor._
import forex.domain.Rate
import interpreters._

object Interpreters {
  def emptyInMemory[F[_]: Sync]: F[RatesCacheAlgebra[F]] =
    Ref.of[F, Map[Rate.Pair, Rate]](Map.empty).map(ref => new InMemory[F](ref))
}
