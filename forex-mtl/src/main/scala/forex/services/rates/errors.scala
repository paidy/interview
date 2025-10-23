package forex.services.rates

object errors {

  sealed trait CustomError
  object CustomError {
    final case class OneFrameLookupFailed(msg: String) extends CustomError
  }

}
