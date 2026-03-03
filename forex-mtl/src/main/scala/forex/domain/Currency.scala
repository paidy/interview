package forex.domain

import cats.Show

sealed trait Currency

object Currency {
  private case object AUD extends Currency
  private case object CAD extends Currency
  private case object CHF extends Currency
  private case object EUR extends Currency
  private case object GBP extends Currency
  private case object NZD extends Currency
  private case object JPY extends Currency
  private case object SGD extends Currency
  private case object USD extends Currency

  val allCurrencyList: List[Currency] = List(AUD, CAD, CHF, EUR, GBP, NZD, JPY, SGD, USD)

  implicit val show: Show[Currency] = Show.show {
    case AUD => "AUD"
    case CAD => "CAD"
    case CHF => "CHF"
    case EUR => "EUR"
    case GBP => "GBP"
    case NZD => "NZD"
    case JPY => "JPY"
    case SGD => "SGD"
    case USD => "USD"
  }

  def fromString(s: String): Either[String, Currency] = s.toUpperCase match {
    case "AUD" => Right(AUD)
    case "CAD" => Right(CAD)
    case "CHF" => Right(CHF)
    case "EUR" => Right(EUR)
    case "GBP" => Right(GBP)
    case "NZD" => Right(NZD)
    case "JPY" => Right(JPY)
    case "SGD" => Right(SGD)
    case "USD" => Right(USD)
    case other => Left(s"Currency code {$other} not implemented yet!")
  }

}
