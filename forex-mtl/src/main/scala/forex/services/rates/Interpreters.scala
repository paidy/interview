package forex.services.rates

import cats.Applicative
import cats.effect.Sync
import interpreters._
import org.http4s.client.Client
import forex.config.OneFrameConfig

object Interpreters {
  def dummy[F[_]: Applicative]: Algebra[F] = new OneFrameDummy[F]()

  // Live interpreter using the One-Frame API
  def live[F[_]: Sync](client: Client[F], config: OneFrameConfig): Algebra[F] =
    new OneFrameLive[F](client, config)
  
  def cached[F[_]: Sync](underlying: Algebra[F], config: OneFrameConfig): Algebra[F] =
    new OneFrameCached[F](underlying, config)

  // Helper for batch get if needed
  def cachedBatch[F[_]: Sync](underlying: Algebra[F], config: OneFrameConfig): OneFrameCached[F] =
    new OneFrameCached[F](underlying, config)
}
