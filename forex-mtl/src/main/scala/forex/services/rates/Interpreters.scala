package forex.services.rates

import cats.Applicative
import forex.services.rates.interpreters._

import scala.annotation.unused

object Interpreters {
  @unused
  def dummy[F[_]: Applicative]: Algebra[F] = new OneFrameDummy[F]()

  def live[F[_]: Applicative]: Algebra[F] = new OneFrameLive[F]()
}
