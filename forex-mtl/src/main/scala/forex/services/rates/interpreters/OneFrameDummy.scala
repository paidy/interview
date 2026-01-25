package forex.services.rates.interpreters

import forex.services.rates.Algebra
import cats.Applicative
import cats.syntax.applicative._
import forex.domain.{ Price, Rate, Timestamp }
import forex.services.rates.errors._

class OneFrameDummy[F[_]: Applicative] extends Algebra[F] {

  override def get(pair: Rate.Pair): F[Error Either Rate] =
    if (pair.from == pair.to)
      (Left(Error.RateNotFound("Rate not available for identical currencies")): Error Either Rate)
        .pure[F]
    else
      (Right(Rate(pair, Price(BigDecimal(100)), Timestamp.now)): Error Either Rate)
        .pure[F]


}
