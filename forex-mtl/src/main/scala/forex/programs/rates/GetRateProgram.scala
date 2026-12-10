package forex.programs.rates

import scala.concurrent.duration._

import cats.Apply
import cats.effect.Clock
import cats.syntax.apply._
import errors._
import forex.domain._
import forex.services.rates.RatesCacheAlgebra

class GetRateProgram[F[_]: Apply: Clock](
    ratesCache: RatesCacheAlgebra[F],
    maxAge: FiniteDuration
) extends GetRateAlgebra[F] {

  override def get(request: Protocol.GetRatesRequest): F[Error Either Rate] =
    (ratesCache.get(request.pair), Clock[F].realTime).mapN(freshRate)

  private def freshRate(cached: Option[Rate], now: FiniteDuration): Error Either Rate =
    cached match {
      case None       => Left(Error.RateNotAvailableYet)
      case Some(rate) =>
        val age = (now.toMillis - rate.timestamp.value.toInstant.toEpochMilli).millis
        if (age > maxAge) Left(Error.StaleRate(age)) else Right(rate)
    }

}

object GetRateProgram {

  def apply[F[_]: Apply: Clock](
      ratesCache: RatesCacheAlgebra[F],
      maxAge: FiniteDuration
  ): GetRateAlgebra[F] = new GetRateProgram[F](ratesCache, maxAge)

}
