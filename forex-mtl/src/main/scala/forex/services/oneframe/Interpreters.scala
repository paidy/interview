package forex.services.oneframe

import cats.effect.Concurrent
import forex.config.OneFrameConfig
import interpreters._
import org.http4s.client.Client

object Interpreters {
  def live[F[_]: Concurrent](client: Client[F], config: OneFrameConfig): OneFrameAlgebra[F] =
    new OneFrameLive[F](client, config)
}
