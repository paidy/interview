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

  test("ErrorResponse encodes to JSON with an error field") {
    ErrorResponse("something went wrong").asJson shouldBe Json.obj(
      "error" -> Json.fromString("something went wrong")
    )
  }

  test("Currency encodes to its currency code") {
    Currency.values.foreach { currency =>
      currency.asJson shouldBe Json.fromString(currency.entryName)
    }
  }

}
