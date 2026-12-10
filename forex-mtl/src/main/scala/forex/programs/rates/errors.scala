package forex.programs.rates

import scala.concurrent.duration.FiniteDuration

object errors {

  sealed trait Error
  object Error {
    case object RateNotAvailableYet extends Error
    final case class StaleRate(age: FiniteDuration) extends Error
  }

}
