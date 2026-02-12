package forex.domain

import cats.Show

case class Currency(code: String) extends AnyVal

object Currency {
  implicit val show: Show[Currency] = Show.show(_.code)

  def fromString(s: String): Either[String, Currency] = {
    val upper = s.trim.toUpperCase
    if (upper.matches("[A-Z]{3}")) Right(Currency(upper))
    else Left(s"Invalid currency code: $s")
  }

  val seedCurrencies: List[Currency] =
    List("AUD", "CAD", "CHF", "EUR", "GBP", "NZD", "JPY", "SGD", "USD", "CNY").map(Currency(_))
}
