package forex.services.cache

import cats.effect.{ ContextShift, IO, Timer }
import forex.config.S3Config
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.s3.S3RatesClient
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.should.Matchers

import scala.concurrent.ExecutionContext
import scala.concurrent.duration._

class RatesCacheSpec extends AnyFreeSpec with Matchers {

  implicit val cs: ContextShift[IO] = IO.contextShift(ExecutionContext.global)
  implicit val timer: Timer[IO] = IO.timer(ExecutionContext.global)

  private val testConfig = S3Config(
    bucket = "test-bucket",
    key = "rates.json",
    region = "us-east-1",
    endpoint = "",
    pollInterval = 1.second,
    initialDelay = 1.hour, // Long delay so poll loop doesn't interfere
    staleWarnAge = 270.seconds,
    staleAlertAge = 300.seconds
  )

  def mockS3Client(data: Option[(List[Rate], String)] = None): S3RatesClient[IO] = {
    var stored: Option[(List[Rate], String)] = data
    new S3RatesClient[IO] {
      def getRates(): IO[Option[(List[Rate], String)]] = IO.pure(stored)
      def setRates(rates: List[Rate], timestamp: String): IO[Unit] =
        IO.delay { stored = Some((rates, timestamp)) }
      def getTimestamp(): IO[Option[String]] = IO.pure(stored.map(_._2))
    }
  }

  "RatesCache" - {
    "should start with empty cache when S3 has no data" in {
      val s3 = mockS3Client(None)
      val (cache, _) = RatesCache.make[IO](s3, testConfig).unsafeRunSync()
      cache.getRates().unsafeRunSync() shouldBe None
    }

    "should update and retrieve rates" in {
      val s3 = mockS3Client(None)
      val testRates = List(
        Rate(
          Rate.Pair(Currency.USD, Currency("EUR")),
          Price(0.85),
          Timestamp.now
        )
      )
      val (cache, _) = RatesCache.make[IO](s3, testConfig).unsafeRunSync()
      cache.updateRates(testRates).unsafeRunSync()
      cache.getRates().unsafeRunSync() shouldBe Some(testRates)
    }

    "should sync from S3 on initialization" in {
      val testRates = List(
        Rate(
          Rate.Pair(Currency.USD, Currency("JPY")),
          Price(110.5),
          Timestamp.now
        )
      )
      val s3 = mockS3Client(Some((testRates, "2026-02-10T00:00:00Z")))
      val (cache, syncJob) = RatesCache.make[IO](s3, testConfig).unsafeRunSync()
      val rates = (for {
        _ <- syncJob.start
        _ <- IO.sleep(300.millis)
        r <- cache.getRates()
      } yield r).unsafeRunSync()
      rates shouldBe Some(testRates)
    }
  }
}
