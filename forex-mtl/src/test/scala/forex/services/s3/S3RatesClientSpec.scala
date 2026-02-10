package forex.services.s3

import cats.effect.IO
import forex.domain.{ Currency, Price, Rate, Timestamp }
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.should.Matchers

import java.time.OffsetDateTime

class S3RatesClientSpec extends AnyFreeSpec with Matchers {

  private val testRates = List(
    Rate(
      pair = Rate.Pair(Currency.USD, Currency("EUR")),
      price = Price(BigDecimal("0.85")),
      timestamp = Timestamp(OffsetDateTime.parse("2026-02-10T00:00:00Z"))
    ),
    Rate(
      pair = Rate.Pair(Currency.USD, Currency("JPY")),
      price = Price(BigDecimal("110.25")),
      timestamp = Timestamp(OffsetDateTime.parse("2026-02-10T00:00:00Z"))
    )
  )

  /** In-memory mock S3 client for unit tests. */
  def mockS3Client(
    initialRates: Option[(List[Rate], String)] = None
  ): S3RatesClient[IO] = {
    var stored: Option[(List[Rate], String)] = initialRates

    new S3RatesClient[IO] {
      override def getRates(): IO[Option[(List[Rate], String)]] =
        IO.pure(stored)

      override def setRates(rates: List[Rate], timestamp: String): IO[Unit] =
        IO.delay { stored = Some((rates, timestamp)) }

      override def getTimestamp(): IO[Option[String]] =
        IO.pure(stored.map(_._2))
    }
  }

  "S3RatesClient (mock)" - {

    "getRates should return None when no data stored" in {
      val client = mockS3Client()
      client.getRates().unsafeRunSync() shouldBe None
    }

    "getRates should return rates after setRates" in {
      val client = mockS3Client()
      val ts = "2026-02-10T00:00:00Z"
      (for {
        _      <- client.setRates(testRates, ts)
        result <- client.getRates()
      } yield result).unsafeRunSync() shouldBe Some((testRates, ts))
    }

    "getTimestamp should return None when no data stored" in {
      val client = mockS3Client()
      client.getTimestamp().unsafeRunSync() shouldBe None
    }

    "getTimestamp should return timestamp after setRates" in {
      val client = mockS3Client()
      val ts = "2026-02-10T00:00:00Z"
      (for {
        _  <- client.setRates(testRates, ts)
        ts <- client.getTimestamp()
      } yield ts).unsafeRunSync() shouldBe Some("2026-02-10T00:00:00Z")
    }

    "setRates should overwrite previous data" in {
      val client = mockS3Client(Some((testRates, "old-ts")))
      val newRates = List(
        Rate(
          pair = Rate.Pair(Currency.USD, Currency("GBP")),
          price = Price(BigDecimal("0.75")),
          timestamp = Timestamp(OffsetDateTime.parse("2026-02-11T00:00:00Z"))
        )
      )
      (for {
        _      <- client.setRates(newRates, "new-ts")
        result <- client.getRates()
      } yield result).unsafeRunSync() shouldBe Some((newRates, "new-ts"))
    }

    "should handle empty rate list" in {
      val client = mockS3Client()
      val ts = "2026-02-10T00:00:00Z"
      (for {
        _      <- client.setRates(List.empty, ts)
        result <- client.getRates()
      } yield result).unsafeRunSync() shouldBe Some((List.empty, ts))
    }
  }
}
