package forex.services.oneframe

import cats.effect.Sync
import forex.config.OneFrameConfig
import interpreters._
import org.http4s.client.Client

object Interpreters {
  def live[F[_]: Sync](client: Client[F], config: OneFrameConfig): Algebra[F] = new OneFrameLive[F](client, config)
}
