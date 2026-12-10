package forex.domain

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class RateSpec extends AnyFunSuite with Matchers {

  test("Pair.of returns None exactly when both currencies are the same") {
    for {
      from <- Currency.values
      to   <- Currency.values
    } {
      val pair = Rate.Pair.of(from, to)

      if (from == to) pair shouldBe None
      else pair.map(p => (p.from, p.to)) shouldBe Some((from, to))
    }
  }

  test("all holds the 72 pairs of different currencies (within One-Frame's measured 339 pairs per request)") {
    Rate.Pair.all.size shouldBe 72
    Rate.Pair.all.distinct.size shouldBe 72
    Rate.Pair.all.size should be <= 339
  }

}
