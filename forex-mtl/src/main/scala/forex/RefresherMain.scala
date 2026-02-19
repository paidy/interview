package forex

import cats.effect.{ ExitCode, IO, IOApp }
import forex.config.ApplicationConfig
import forex.services.oneframe.OneFrameClient
import forex.services.refresher.RefresherService
import forex.services.s3.S3RatesClient
import org.http4s.blaze.client.BlazeClientBuilder
import pureconfig.ConfigSource
import pureconfig.generic.auto._

import scala.concurrent.ExecutionContext

/**
 * Refresher executable for K8s CronJob.
 *
 * Usage:
 * - Runs as a K8s CronJob every 4 minutes
 * - Fetches all rates from One-Frame API
 * - Writes to S3 for API pods to consume
 *
 * Configuration:
 * - Reads from application.conf
 * - Env vars: S3_BUCKET, S3_KEY, AWS_REGION, S3_ENDPOINT, ONEFRAME_URL, ONEFRAME_TOKEN
 *
 * Exit codes:
 * - 0: Success
 * - 1: Failure (will trigger K8s retry)
 */
object RefresherMain extends IOApp {

  override def run(args: List[String]): IO[ExitCode] = {
    val configIO = IO {
      ConfigSource.default.at("app").loadOrThrow[ApplicationConfig]
    }

    configIO.flatMap { config =>
      // Create HTTP client
      BlazeClientBuilder[IO](ExecutionContext.global)
        .withRequestTimeout(config.oneFrame.timeout)
        .resource
        .use { httpClient =>
          // Create S3 client
          val s3Client = S3RatesClient.make[IO](config.ratesStore)

          // Create One-Frame client
          val oneFrameConfig = OneFrameClient.Config(
            baseUrl = config.oneFrame.baseUrl,
            token = config.oneFrame.token,
            timeout = config.oneFrame.timeout,
            maxRetries = config.oneFrame.maxRetries
          )
          val oneFrameClient = OneFrameClient.make[IO](httpClient, oneFrameConfig)

          // Create refresher service
          val refresher = RefresherService.make[IO](oneFrameClient, s3Client)

          // Run refresh
          refresher.refresh().flatMap {
            case Right(count) =>
              IO.delay(println(s"Successfully refreshed $count rates")) *>
                IO.pure(ExitCode.Success)

            case Left(error) =>
              IO.delay(System.err.println(s"Refresh failed: $error")) *>
                IO.pure(ExitCode.Error)
          }
        }
    }.handleErrorWith { error =>
      IO.delay(System.err.println(s"Fatal error: ${error.getMessage}")) *>
        IO.delay(error.printStackTrace()) *>
        IO.pure(ExitCode.Error)
    }
  }
}
