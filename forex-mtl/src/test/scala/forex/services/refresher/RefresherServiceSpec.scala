package forex.services.refresher

import cats.effect.IO
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.oneframe.OneFrameClient
import forex.services.oneframe.errors.{ Error => OneFrameError }
import forex.services.s3.S3RatesClient
import org.scalatest.freespec.AnyFreeSpec
import org.scalatest.matchers.should.Matchers

import java.time.OffsetDateTime

class RefresherServiceSpec extends AnyFreeSpec with Matchers {

  def mockS3Client(
    onSet: (List[Rate], String) => IO[Unit] = (_, _) => IO.unit
  ): S3RatesClient[IO] =
    new S3RatesClient[IO] {
      override def getRates(): IO[Option[(List[Rate], String)]] = IO.pure(None)
      override def setRates(rates: List[Rate], timestamp: String): IO[Unit] = onSet(rates, timestamp)
      override def getTimestamp(): IO[Option[String]] = IO.pure(None)
    }

  "RefresherService" - {

    "refresh" - {
      "should fetch from One-Frame and write to S3 on success" in {
        val mockRates = List(
          Rate(
            pair = Rate.Pair(Currency.USD, Currency("EUR")),
            price = Price(BigDecimal("0.85")),
            timestamp = Timestamp(OffsetDateTime.now())
          ),
          Rate(
            pair = Rate.Pair(Currency.USD, Currency("JPY")),
            price = Price(BigDecimal("110.25")),
            timestamp = Timestamp(OffsetDateTime.now())
          )
        )

        var s3Writes: List[(List[Rate], String)] = List.empty

        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Right(mockRates))
        }

        val s3Client = mockS3Client(
          onSet = (rates, ts) => IO.delay { s3Writes = s3Writes :+ (rates, ts) }
        )

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result shouldBe Right(2)
        s3Writes should have size 1
        s3Writes.head._1 shouldBe mockRates
      }

      "should return error when One-Frame API fails" in {
        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Left(OneFrameError.OneFrameLookupFailed("API timeout")))
        }

        val s3Client = mockS3Client()

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result.isLeft shouldBe true
        result.left.toOption.get should include("One-Frame API error")
      }

      "should not write to S3 when One-Frame fails" in {
        var s3WriteCount = 0

        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Left(OneFrameError.OneFrameLookupFailed("API error")))
        }

        val s3Client = mockS3Client(
          onSet = (_, _) => IO.delay { s3WriteCount += 1 }
        )

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result.isLeft shouldBe true
        s3WriteCount shouldBe 0
      }

      "should handle S3 write failures" in {
        val mockRates = List(
          Rate(
            pair = Rate.Pair(Currency.USD, Currency("EUR")),
            price = Price(BigDecimal("0.85")),
            timestamp = Timestamp(OffsetDateTime.now())
          )
        )

        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Right(mockRates))
        }

        val s3Client = mockS3Client(
          onSet = (_, _) => IO.raiseError(new RuntimeException("S3 connection failed"))
        )

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result.isLeft shouldBe true
        result.left.toOption.get should include("Unexpected error")
      }

      "should return correct rate count on success" in {
        val mockRates = (1 to 150).map { i =>
          Rate(
            pair = Rate.Pair(Currency.USD, Currency("EUR")),
            price = Price(BigDecimal(s"0.$i")),
            timestamp = Timestamp(OffsetDateTime.now())
          )
        }.toList

        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Right(mockRates))
        }

        val s3Client = mockS3Client()

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result shouldBe Right(150)
      }

      "should handle empty rate list from One-Frame" in {
        val mockOneFrameClient = new OneFrameClient[IO] {
          override def getAllRates(): IO[OneFrameError Either List[Rate]] =
            IO.pure(Right(List.empty))
        }

        var s3Writes: List[(List[Rate], String)] = List.empty

        val s3Client = mockS3Client(
          onSet = (rates, ts) => IO.delay { s3Writes = s3Writes :+ (rates, ts) }
        )

        val refresher = RefresherService.make[IO](mockOneFrameClient, s3Client)
        val result = refresher.refresh().unsafeRunSync()

        result shouldBe Right(0)
        s3Writes should have size 1
        s3Writes.head._1 shouldBe List.empty
      }
    }
  }
}
