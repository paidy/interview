package forex.services.cache

import cats.effect.{ Concurrent, Sync, Timer }
import cats.effect.concurrent.Ref
import cats.syntax.flatMap._
import cats.syntax.functor._
import cats.syntax.applicativeError._
import forex.config.S3Config
import forex.domain.Rate
import forex.services.s3.S3RatesClient
import org.slf4j.LoggerFactory

import java.time.{ Duration, Instant }

/**
 * In-memory cache for rates.
 *
 * Adaptive S3 polling: after a successful sync, sleep initialDelay (4m10s),
 * then poll every pollInterval (5s) until a new timestamp is detected.
 * Staleness tiers: warn at staleWarnAge, error at staleAlertAge.
 */
trait RatesCache[F[_]] {
  def getRates(): F[Option[List[Rate]]]
  def updateRates(rates: List[Rate]): F[Unit]
}

object RatesCache {

  private val logger = LoggerFactory.getLogger(getClass)

  /**
   * Create in-memory cache with adaptive S3 polling.
   *
   * @return (cache, syncJob) — syncJob should be started as a background fiber.
   */
  def make[F[_]: Concurrent: Timer](
    s3Client: S3RatesClient[F],
    s3Config: S3Config
  ): F[(RatesCache[F], F[Unit])] = {

    for {
      cacheRef     <- Ref.of[F, Option[List[Rate]]](None)
      lastTsRef    <- Ref.of[F, Option[String]](None)
      lastSyncRef  <- Ref.of[F, Option[Instant]](None)

      cache = new RatesCache[F] {
        override def getRates(): F[Option[List[Rate]]] =
          cacheRef.get
        override def updateRates(rates: List[Rate]): F[Unit] =
          cacheRef.set(Some(rates))
      }

      syncJob = adaptivePollLoop(cacheRef, lastTsRef, lastSyncRef, s3Client, s3Config)
    } yield (cache, syncJob)
  }

  private def adaptivePollLoop[F[_]: Concurrent: Timer](
    cacheRef: Ref[F, Option[List[Rate]]],
    lastTsRef: Ref[F, Option[String]],
    lastSyncRef: Ref[F, Option[Instant]],
    s3Client: S3RatesClient[F],
    config: S3Config
  ): F[Unit] = {
    // 1. Initial fetch
    val loop: F[Unit] = syncOnce(cacheRef, lastTsRef, lastSyncRef, s3Client).flatMap { _ =>
      // 2. Sleep initialDelay, then poll
      Timer[F].sleep(config.initialDelay).flatMap { _ =>
        pollUntilNew(cacheRef, lastTsRef, lastSyncRef, s3Client, config)
      }
    }
    // Repeat forever
    loop.handleErrorWith { error =>
      Sync[F].delay(logger.error(s"Sync loop error, restarting: ${error.getMessage}", error))
    }.flatMap { _ =>
      adaptivePollLoop(cacheRef, lastTsRef, lastSyncRef, s3Client, config)
    }
  }

  private def pollUntilNew[F[_]: Concurrent: Timer](
    cacheRef: Ref[F, Option[List[Rate]]],
    lastTsRef: Ref[F, Option[String]],
    lastSyncRef: Ref[F, Option[Instant]],
    s3Client: S3RatesClient[F],
    config: S3Config
  ): F[Unit] = {
    checkStaleness(lastSyncRef, config).flatMap { _ =>
      s3Client.getTimestamp().flatMap { remoteTs =>
        lastTsRef.get.flatMap { localTs =>
          if (remoteTs.isDefined && remoteTs != localTs) {
            // New data detected
            syncOnce(cacheRef, lastTsRef, lastSyncRef, s3Client)
          } else {
            // No change, sleep and poll again
            Timer[F].sleep(config.pollInterval).flatMap { _ =>
              pollUntilNew(cacheRef, lastTsRef, lastSyncRef, s3Client, config)
            }
          }
        }
      }
    }.handleErrorWith { error =>
      Sync[F].delay(logger.error(s"Poll error: ${error.getMessage}", error)).flatMap { _ =>
        Timer[F].sleep(config.pollInterval).flatMap { _ =>
          pollUntilNew(cacheRef, lastTsRef, lastSyncRef, s3Client, config)
        }
      }
    }
  }

  private def syncOnce[F[_]: Concurrent](
    cacheRef: Ref[F, Option[List[Rate]]],
    lastTsRef: Ref[F, Option[String]],
    lastSyncRef: Ref[F, Option[Instant]],
    s3Client: S3RatesClient[F]
  ): F[Unit] = {
    (for {
      _ <- Sync[F].delay(logger.info("Syncing rates from S3..."))
      startTime = System.currentTimeMillis()
      result <- s3Client.getRates()
      _ <- result match {
        case Some((rates, timestamp)) =>
          for {
            _ <- cacheRef.set(Some(rates))
            _ <- lastTsRef.set(Some(timestamp))
            _ <- lastSyncRef.set(Some(Instant.now()))
            duration = System.currentTimeMillis() - startTime
            _ <- Sync[F].delay(logger.info(s"Synced ${rates.size} rates from S3 in ${duration}ms (ts=$timestamp)"))
          } yield ()
        case None =>
          Sync[F].delay(logger.warn("No rates in S3, keeping current cache"))
      }
    } yield ()).handleErrorWith { error =>
      Sync[F].delay(logger.error(s"Sync failed: ${error.getMessage}", error))
    }
  }

  private def checkStaleness[F[_]: Sync](
    lastSyncRef: Ref[F, Option[Instant]],
    config: S3Config
  ): F[Unit] = {
    lastSyncRef.get.flatMap {
      case Some(lastSync) =>
        Sync[F].delay {
          val age = Duration.between(lastSync, Instant.now())
          val ageSeconds = age.getSeconds
          val alertSeconds = config.staleAlertAge.toSeconds
          val warnSeconds = config.staleWarnAge.toSeconds
          if (ageSeconds >= alertSeconds) {
            logger.error(s"Rates data is stale: ${ageSeconds}s since last sync (alert threshold: ${alertSeconds}s)")
          } else if (ageSeconds >= warnSeconds) {
            logger.warn(s"Rates data is aging: ${ageSeconds}s since last sync (warn threshold: ${warnSeconds}s)")
          }
        }
      case None => Sync[F].unit
    }
  }
}
