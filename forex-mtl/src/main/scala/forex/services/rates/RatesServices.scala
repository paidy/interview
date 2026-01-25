package forex.services.rates

import cats.Monad
import cats.syntax.flatMap._
import forex.domain.Rate
import forex.services.rates.cache.RateCache
import forex.services.rates.errors.Error

object RatesServices {

  def live[F[_]: Monad](
                         oneFrame: Algebra[F],
                         cache: RateCache[F]
                       ): Algebra[F] =
    new Algebra[F] {

      override def get(pair: Rate.Pair): F[Error Either Rate] =
        cache.get(pair).flatMap {
          case Some(rate) =>
            Monad[F].pure(Right(rate))

          case None =>
            oneFrame.get(pair).flatMap {
              case Right(rate) =>
                cache.put(rate).flatMap(_ => Monad[F].pure(Right(rate)))

              case Left(error) =>
                Monad[F].pure(Left(error))
            }
        }
    }

  def dummy[F[_]: Monad]: Algebra[F] =
    Interpreters.dummy[F]
}
