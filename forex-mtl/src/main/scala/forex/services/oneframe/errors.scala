package forex.services.oneframe

import forex.domain.Rate

object errors {

  sealed trait Error
  object Error {
    final case class Rejected(message: String) extends Error
    final case class MissingPairs(pairs: List[Rate.Pair]) extends Error
    final case class UnexpectedResponse(message: String) extends Error
    final case class RequestFailed(cause: Throwable) extends Error
  }

}
