package forex.domain

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class CurrencySpec extends AnyFlatSpec with Matchers {

  private val validCodes = Currency.allCurrencyList.map(c => c.toString)

  "Currency.fromString" should "parse all 9 supported currencies" in {
    validCodes.foreach { code =>
      Currency.fromString(code).isRight shouldBe true
    }
  }

  it should "be case-insensitive" in {
    validCodes.foreach { code =>
      Currency.fromString(code.toLowerCase) shouldBe Currency.fromString(code)
    }
  }

  it should "return Left for unknown currencies" in {
    Currency.fromString("XXX").isLeft shouldBe true
    Currency.fromString("US").isLeft shouldBe true
    Currency.fromString("USDUSD").isLeft shouldBe true
    Currency.fromString("").isLeft shouldBe true
  }

}
