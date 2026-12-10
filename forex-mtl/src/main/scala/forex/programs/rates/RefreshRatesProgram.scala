package forex.programs.rates

import scala.concurrent.duration._

import cats.data.NonEmptyList
import cats.effect.Temporal
import cats.syntax.flatMap._
import cats.syntax.functor._
import forex.config.RatesConfig
import forex.domain.Rate
import forex.services.oneframe.OneFrameAlgebra
import forex.services.oneframe.errors.{ Error => OneFrameError }
import forex.services.rates.RatesCacheAlgebra
import org.typelevel.log4cats.Logger

class RefreshRatesProgram[F[_]: Temporal: Logger](
    oneFrame: OneFrameAlgebra[F],
    ratesCache: RatesCacheAlgebra[F],
    pairs: NonEmptyList[Rate.Pair],
    config: RatesConfig,
    startedAt: FiniteDuration
) extends RefreshRatesAlgebra[F] {

  override def refresh: F[Unit] =
    attempt(retriesLeft = config.maxRetries)

  override def refreshForever: F[Nothing] =
    (awaitNextTick >> refresh).foreverM[Nothing]

  private def awaitNextTick: F[Unit] =
    now.flatMap { current =>
      val ticksSoFar = (current - startedAt).toNanos / config.refreshInterval.toNanos
      val nextTick   = startedAt + config.refreshInterval * (ticksSoFar + 1)
      Temporal[F].sleep(nextTick - current)
    }

  private def now: F[FiniteDuration] =
    Temporal[F].monotonic

  private def attempt(retriesLeft: Int): F[Unit] =
    oneFrame.get(pairs).flatMap {
      case Right(rates)                   => ratesCache.put(rates) >> Logger[F].info("Rates refreshed")
      case Left(error) if retriesLeft > 0 =>
        logRetry(error) >> Temporal[F].sleep(config.retryDelay) >> attempt(retriesLeft - 1)
      case Left(error)                    => logGiveUp(error)
    }

  private def logRetry(error: OneFrameError): F[Unit] = {
    val retrying = s"retrying in ${config.retryDelay}"
    error match {
      case OneFrameError.RequestFailed(cause) => Logger[F].warn(cause)(s"Fetching rates failed, $retrying")
      case _                                  => Logger[F].warn(s"Fetching rates failed with $error, $retrying")
    }
  }

  private def logGiveUp(error: OneFrameError): F[Unit] =
    error match {
      case OneFrameError.RequestFailed(cause) => Logger[F].error(cause)("Fetching rates failed, no retries left")
      case _                                  => Logger[F].error(s"Fetching rates failed with $error, no retries left")
    }

}

object RefreshRatesProgram {

  def make[F[_]: Temporal: Logger](
      oneFrame: OneFrameAlgebra[F],
      ratesCache: RatesCacheAlgebra[F],
      pairs: NonEmptyList[Rate.Pair],
      config: RatesConfig
  ): F[RefreshRatesAlgebra[F]] =
    Temporal[F].monotonic.map { startedAt =>
      new RefreshRatesProgram[F](oneFrame, ratesCache, pairs, config, startedAt)
    }

}
