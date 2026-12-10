package forex.programs.rates

import scala.concurrent.duration._

import cats.Apply
import cats.effect.Clock
import cats.syntax.apply._
import errors._
import forex.domain._
import forex.services.RatesService

class GetRateProgram[F[_]: Apply: Clock](
    ratesService: RatesService[F],
    maxAge: FiniteDuration
) extends Algebra[F] {

  override def get(request: Protocol.GetRatesRequest): F[Error Either Rate] =
    (ratesService.get(request.pair), Clock[F].realTime(MILLISECONDS)).mapN(freshRate)

  private def freshRate(cached: Option[Rate], nowMillis: Long): Error Either Rate =
    cached match {
      case None       => Left(Error.RateNotAvailableYet)
      case Some(rate) =>
        val age = (nowMillis - rate.timestamp.value.toInstant.toEpochMilli).millis
        if (age > maxAge) Left(Error.StaleRate(age)) else Right(rate)
    }

}

object GetRateProgram {

  def apply[F[_]: Apply: Clock](
      ratesService: RatesService[F],
      maxAge: FiniteDuration
  ): Algebra[F] = new GetRateProgram[F](ratesService, maxAge)

}
