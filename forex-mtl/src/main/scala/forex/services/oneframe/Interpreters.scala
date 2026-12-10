package forex.services.oneframe

import scala.concurrent.duration.FiniteDuration

import cats.effect.Temporal
import forex.config.OneFrameConfig
import interpreters._
import org.http4s.client.Client

object Interpreters {
  def live[F[_]: Temporal](
      client: Client[F],
      config: OneFrameConfig,
      requestTimeout: FiniteDuration
  ): OneFrameAlgebra[F] =
    new OneFrameLive[F](client, config, requestTimeout)
}
