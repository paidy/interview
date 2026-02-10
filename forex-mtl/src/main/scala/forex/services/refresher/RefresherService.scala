package forex.services.refresher

import cats.effect.Sync
import cats.syntax.applicativeError._
import cats.syntax.flatMap._
import cats.syntax.functor._
import forex.services.oneframe.OneFrameClient
import forex.services.s3.S3RatesClient
import org.slf4j.LoggerFactory

/**
 * Refresher service for CronJob.
 *
 * Responsibility:
 * - Fetch all rates from One-Frame API
 * - Write to S3 for API pods to consume (with metadata timestamp)
 * - Run every 4 minutes (360 calls/day)
 */
class RefresherService[F[_]: Sync](
  oneFrameClient: OneFrameClient[F],
  s3Client: S3RatesClient[F]
) {

  private val logger = LoggerFactory.getLogger(getClass)

  def refresh(): F[Either[String, Int]] = {
    val startTime = System.currentTimeMillis()

    (for {
      _     <- Sync[F].delay(logger.info("Starting refresh from One-Frame API..."))
      result <- oneFrameClient.getAllRates()

      count <- result match {
        case Right(rates) =>
          val latestTimestamp =
            if (rates.nonEmpty) rates.map(_.timestamp.value.toString).max
            else java.time.OffsetDateTime.now().toString
          for {
            _ <- s3Client.setRates(rates, latestTimestamp)
            duration = System.currentTimeMillis() - startTime
            _ <- Sync[F].delay(logger.info(s"Refreshed ${rates.size} rates in ${duration}ms (ts=$latestTimestamp)"))
          } yield (Right(rates.size): Either[String, Int])

        case Left(error) =>
          val duration = System.currentTimeMillis() - startTime
          val errorMsg = s"One-Frame API error: $error"
          Sync[F].delay {
            logger.error(s"Refresh failed after ${duration}ms: $errorMsg")
            (Left(errorMsg): Either[String, Int])
          }
      }
    } yield count).handleErrorWith { throwable =>
      val duration = System.currentTimeMillis() - startTime
      val errorMsg = s"Unexpected error: ${throwable.getMessage}"
      Sync[F].delay {
        logger.error(s"Refresh failed after ${duration}ms: $errorMsg", throwable)
        Left(errorMsg)
      }
    }
  }
}

object RefresherService {
  def make[F[_]: Sync](
    oneFrameClient: OneFrameClient[F],
    s3Client: S3RatesClient[F]
  ): RefresherService[F] =
    new RefresherService[F](oneFrameClient, s3Client)
}
