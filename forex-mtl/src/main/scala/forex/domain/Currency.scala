package forex.domain

import cats.Show

/** ISO 4217 currency code (3-letter). Supports all current ISO 4217 currencies. */
final case class Currency(code: String)

object Currency {

  val USD: Currency = Currency("USD")

  /** All currencies supported by One-Frame (151 currencies — all ISO 4217 minus SLE, SSP, VES, ZWL). */
  val oneFrameCurrencies: List[Currency] = List(
    "AED", "AFN", "ALL", "AMD", "ANG", "AOA", "ARS", "AUD", "AWG", "AZN",
    "BAM", "BBD", "BDT", "BGN", "BHD", "BIF", "BMD", "BND", "BOB", "BRL",
    "BSD", "BTN", "BWP", "BYN", "BZD", "CAD", "CDF", "CHF", "CLP", "CNY",
    "COP", "CRC", "CUP", "CVE", "CZK", "DJF", "DKK", "DOP", "DZD", "EGP",
    "ERN", "ETB", "EUR", "FJD", "FKP", "GBP", "GEL", "GHS", "GIP", "GMD",
    "GNF", "GTQ", "GYD", "HKD", "HNL", "HRK", "HTG", "HUF", "IDR", "ILS",
    "INR", "IQD", "IRR", "ISK", "JMD", "JOD", "JPY", "KES", "KGS", "KHR",
    "KMF", "KRW", "KWD", "KYD", "KZT", "LAK", "LBP", "LKR", "LRD", "LSL",
    "LYD", "MAD", "MDL", "MGA", "MKD", "MMK", "MNT", "MOP", "MRU", "MUR",
    "MVR", "MWK", "MXN", "MYR", "MZN", "NAD", "NGN", "NIO", "NOK", "NPR",
    "NZD", "OMR", "PAB", "PEN", "PGK", "PHP", "PKR", "PLN", "PYG", "QAR",
    "RON", "RSD", "RUB", "RWF", "SAR", "SBD", "SCR", "SDG", "SEK", "SGD",
    "SHP", "SLL", "SOS", "SRD", "STN", "SYP", "SZL", "THB",
    "TJS", "TMT", "TND", "TOP", "TRY", "TTD", "TWD", "TZS", "UAH", "UGX",
    "USD", "UYU", "UZS", "VND", "VUV", "WST", "XAF", "XCD", "XOF",
    "XPF", "YER", "ZAR", "ZMW"
  ).map(Currency(_))

  /** All currencies we fetch from One-Frame. */
  val allCurrencies: List[Currency] = oneFrameCurrencies

  private val supportedCodes: Set[String] = oneFrameCurrencies.map(_.code).toSet

  implicit val show: Show[Currency] = Show.show(_.code)

  def fromString(s: String): Option[Currency] = {
    val c = s.toUpperCase
    if (c.length == 3 && supportedCodes.contains(c)) Some(Currency(c))
    else None
  }
}
