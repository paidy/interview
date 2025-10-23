package forex.services.rates

import forex.domain.Rate
import errors._

trait Algebra[F[_]] {
  def get(pair: Rate.Pair): F[CustomError Either Rate]
//  def getSeq(pair: Seq[Rate.Pair]): F[CustomError Either Seq[Rate]]
}
