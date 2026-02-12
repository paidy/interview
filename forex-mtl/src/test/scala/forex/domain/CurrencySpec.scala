package forex.domain

import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class CurrencySpec extends AnyWordSpec with Matchers {

  "Currency.fromString" should {
    "accept valid 3-letter currency codes" in {
      Currency.fromString("USD") shouldBe Right(Currency("USD"))
    }

    "be case-insensitive" in {
      Currency.fromString("usd") shouldBe Right(Currency("USD"))
    }

    "trim whitespace" in {
      Currency.fromString("  JPY  ") shouldBe Right(Currency("JPY"))
    }

    "reject codes that are not 3 letters" in {
      Currency.fromString("ABCD").isLeft shouldBe true
      Currency.fromString("AB").isLeft shouldBe true
      Currency.fromString("").isLeft shouldBe true
    }

    "reject codes with non-alpha characters" in {
      Currency.fromString("12A").isLeft shouldBe true
      Currency.fromString("U$D").isLeft shouldBe true
    }
  }
}
