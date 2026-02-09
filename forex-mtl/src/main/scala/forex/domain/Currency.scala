package forex.domain

import cats.Show

case class Currency(code: String) extends AnyVal

object Currency {
  implicit val show: Show[Currency] = Show.show(_.code)

  def fromString(s: String): Currency = {
    val upper = s.trim.toUpperCase
    require(upper.matches("[A-Z]{3}"), s"Invalid currency code: $s")
    Currency(upper)
  }

  val seedCurrencies: List[Currency] =
    List("AUD", "CAD", "CHF", "EUR", "GBP", "NZD", "JPY", "SGD", "USD").map(Currency(_))
}
