package forex.services.rates

import cats.Applicative
import cats.effect.{ Sync, Timer }
import forex.config.RateServiceConfig
import forex.services.rates.interpreters._
import org.http4s.client.Client

import scala.annotation.unused

object Interpreters {
  @unused
  def dummy[F[_]: Applicative]: Algebra[F] = new OneFrameDummy[F]()

  def live[F[_]: Sync: Timer](client: Client[F], config: RateServiceConfig): F[Algebra[F]] =
    OneFrameLive[F](client, config)
}
