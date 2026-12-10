package forex.domain

import cats.syntax.show._
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class CurrencySpec extends AnyFunSuite with Matchers {

  test("supports exactly nine currencies") {
    Currency.values should contain theSameElementsAs List(
      Currency.AUD,
      Currency.CAD,
      Currency.CHF,
      Currency.EUR,
      Currency.GBP,
      Currency.NZD,
      Currency.JPY,
      Currency.SGD,
      Currency.USD
    )
  }

  test("parsing reads every currency code whatever its case") {
    Currency.values.foreach { currency =>
      Currency.withNameInsensitiveOption(currency.show) shouldBe Some(currency)
      Currency.withNameInsensitiveOption(currency.show.toLowerCase) shouldBe Some(currency)
    }
    Currency.withNameInsensitiveOption("uSd") shouldBe Some(Currency.USD)
  }

  test("parsing an unknown code gives None") {
    Currency.withNameInsensitiveOption("XYZ") shouldBe None
    Currency.withNameInsensitiveOption("") shouldBe None
  }

  test("parsing does not trim surrounding whitespace") {
    Currency.withNameInsensitiveOption(" USD") shouldBe None
    Currency.withNameInsensitiveOption("USD ") shouldBe None
    Currency.withNameInsensitiveOption(" USD ") shouldBe None
  }

}
