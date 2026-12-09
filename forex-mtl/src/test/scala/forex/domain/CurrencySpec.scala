package forex.domain

import cats.syntax.show._
import org.scalacheck.Gen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.scalatestplus.scalacheck.ScalaCheckPropertyChecks

class CurrencySpec extends AnyFunSuite with Matchers with ScalaCheckPropertyChecks {

  private val codes = Currency.values.map(_.show)

  private val currencyWithMixedCaseCode: Gen[(Currency, String)] =
    for {
      currency <- Gen.oneOf(Currency.values)
      upper    <- Gen.listOfN(currency.show.length, Gen.oneOf(true, false))
    } yield {
      val code = currency.show.zip(upper).map { case (c, up) => if (up) c.toUpper else c.toLower }.mkString
      (currency, code)
    }

  private val threeLettersNotACode: Gen[String] =
    Gen.listOfN(3, Gen.alphaChar).map(_.mkString).suchThat(s => !codes.contains(s.toUpperCase))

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

  test("parsing reads every currency code in upper and lower case") {
    Currency.values.foreach { currency =>
      Currency.withNameInsensitiveOption(currency.show) shouldBe Some(currency)
      Currency.withNameInsensitiveOption(currency.show.toLowerCase) shouldBe Some(currency)
    }
  }

  test("parsing an unknown code gives None") {
    Currency.withNameInsensitiveOption("XYZ") shouldBe None
    Currency.withNameInsensitiveOption("") shouldBe None
  }

  test("parsing reads a currency code in any mix of upper and lower case") {
    forAll(currencyWithMixedCaseCode) {
      case (currency, code) =>
        Currency.withNameInsensitiveOption(code) shouldBe Some(currency)
    }
  }

  test("parsing any three letters that are not a currency code gives None") {
    forAll(threeLettersNotACode) { s =>
      Currency.withNameInsensitiveOption(s) shouldBe None
    }
  }

  test("parsing does not trim surrounding whitespace") {
    Currency.withNameInsensitiveOption(" USD") shouldBe None
    Currency.withNameInsensitiveOption("USD ") shouldBe None
    Currency.withNameInsensitiveOption(" USD ") shouldBe None
  }

}
