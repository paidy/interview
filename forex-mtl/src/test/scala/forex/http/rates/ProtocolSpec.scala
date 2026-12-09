package forex.http.rates

import java.time.OffsetDateTime

import forex.domain.{ Currency, Price, Timestamp }
import forex.http.rates.Protocol._
import io.circe.Json
import io.circe.syntax._
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ProtocolSpec extends AnyFunSuite with Matchers {

  test("GetApiResponse encodes to JSON with from, to, price and timestamp") {
    val response = GetApiResponse(
      from = Currency.USD,
      to = Currency.JPY,
      price = Price(BigDecimal("0.71810472")),
      timestamp = Timestamp(OffsetDateTime.parse("2019-01-01T00:00:00Z"))
    )

    response.asJson shouldBe Json.obj(
      "from" -> Json.fromString("USD"),
      "to" -> Json.fromString("JPY"),
      "price" -> Json.fromBigDecimal(BigDecimal("0.71810472")),
      "timestamp" -> Json.fromString("2019-01-01T00:00:00Z")
    )
  }

  test("Currency encodes to its currency code") {
    val currencies: List[(Currency, String)] = List(
      Currency.AUD -> "AUD",
      Currency.CAD -> "CAD",
      Currency.CHF -> "CHF",
      Currency.EUR -> "EUR",
      Currency.GBP -> "GBP",
      Currency.NZD -> "NZD",
      Currency.JPY -> "JPY",
      Currency.SGD -> "SGD",
      Currency.USD -> "USD"
    )

    currencies.foreach {
      case (currency, code) =>
        currency.asJson shouldBe Json.fromString(code)
    }
  }

}
