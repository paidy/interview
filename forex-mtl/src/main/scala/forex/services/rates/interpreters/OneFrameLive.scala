package forex.services.rates.interpreters

import cats.Applicative
import cats.syntax.applicative._
import cats.syntax.either._
import forex.domain.{ Price, Rate, Timestamp }
import forex.services.rates.Algebra
import forex.services.rates.errors._

/**
 *
 * Upstream one-frame service to fetch live currency conversion rates
 *
 * Currently returns dummy response
 * TODO: Replace with actual upstream service call
 *
 */
class OneFrameLive[F[_]: Applicative] extends Algebra[F] {

  override def get(pair: Rate.Pair): F[Error Either Rate] =
    Rate(pair, Price(BigDecimal(111)), Timestamp.now).asRight[Error].pure[F]

}
