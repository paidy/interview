package forex.services.rates

import cats.Applicative
import cats.effect.Sync
import forex.config.RateServiceConfig
import forex.services.rates.interpreters._
import org.http4s.client.Client

import scala.annotation.unused

object Interpreters {
  @unused
  def dummy[F[_]: Applicative]: Algebra[F] = new OneFrameDummy[F]()

  def live[F[_]: Sync](client: Client[F], config: RateServiceConfig): Algebra[F] =
    new OneFrameLive[F](client, config)
}
