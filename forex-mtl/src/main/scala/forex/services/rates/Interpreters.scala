package forex.services.rates

import cats.effect.Sync
import cats.effect.concurrent.Ref
import cats.syntax.functor._
import forex.domain.Rate
import interpreters._

object Interpreters {
  def emptyInMemory[F[_]: Sync]: F[Algebra[F]] =
    Ref.of[F, Map[Rate.Pair, Rate]](Map.empty).map(ref => new InMemory[F](ref))
}
