package forex.services.rates.interpreters

import java.time.OffsetDateTime

import cats.data.NonEmptyList
import cats.effect.{ IO, Ref }
import cats.effect.unsafe.implicits.global
import forex.domain.{ Currency, Price, Rate, Timestamp }
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class InMemorySpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private val usdJpy = Rate.Pair.of(Currency.USD, Currency.JPY).get
  private val eurGbp = Rate.Pair.of(Currency.EUR, Currency.GBP).get

  private def rate(pair: Rate.Pair, price: String): Rate =
    Rate(pair, Price(BigDecimal(price)), Timestamp(OffsetDateTime.parse("2026-12-09T17:05:24.473Z")))

  private def emptyCache(): InMemory[IO] =
    new InMemory[IO](Ref.of[IO, Map[Rate.Pair, Rate]](Map.empty).unsafeRunSync())

  test("an empty cache has no rate") {
    Given("an empty cache")
    val cache = emptyCache()

    When("a rate is looked up")
    val result = cache.get(usdJpy).unsafeRunSync()

    Then("there is none")
    result shouldBe None
  }

  test("get returns the stored rate for its pair") {
    Given("a cache holding rates for USD/JPY and EUR/GBP")
    val cache = emptyCache()
    cache.put(NonEmptyList.of(rate(usdJpy, "0.7"), rate(eurGbp, "0.85"))).unsafeRunSync()

    When("the rate for EUR/GBP is looked up")
    val result = cache.get(eurGbp).unsafeRunSync()

    Then("it is the stored EUR/GBP rate")
    result shouldBe Some(rate(eurGbp, "0.85"))
  }

  test("put replaces the whole set of rates") {
    Given("a cache holding rates for USD/JPY and EUR/GBP")
    val cache = emptyCache()
    cache.put(NonEmptyList.of(rate(usdJpy, "0.7"), rate(eurGbp, "0.85"))).unsafeRunSync()

    When("a new set holding only EUR/GBP is put")
    cache.put(NonEmptyList.of(rate(eurGbp, "0.9"))).unsafeRunSync()

    Then("USD/JPY is gone")
    cache.get(usdJpy).unsafeRunSync() shouldBe None

    And("EUR/GBP is the new rate")
    cache.get(eurGbp).unsafeRunSync() shouldBe Some(rate(eurGbp, "0.9"))
  }

}
