package forex.services.oneframe

import cats.data.NonEmptyList
import forex.domain.Rate
import errors._

trait OneFrameAlgebra[F[_]] {
  def get(pairs: NonEmptyList[Rate.Pair]): F[Error Either NonEmptyList[Rate]]
}
