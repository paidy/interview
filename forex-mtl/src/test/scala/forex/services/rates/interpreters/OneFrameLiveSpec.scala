package forex.services.rates.interpreters

import cats.effect.IO
import forex.config.OneFrameConfig
import forex.domain.{ Currency, Rate }
import org.http4s.{ HttpApp, Response, Status }
import org.http4s.client.Client
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

class OneFrameLiveSpec extends AnyWordSpec with Matchers {

  private val config = OneFrameConfig("localhost", 8080, "test-token")
  private val usdJpy = Rate.Pair(Currency("USD"), Currency("JPY"))

  private def clientReturning(body: String, status: Status = Status.Ok): Client[IO] =
    Client.fromHttpApp[IO](HttpApp.pure(Response[IO](status).withEntity(body)))

  "OneFrameLive" should {
    "parse a successful response" in {
      val json =
        """[{"from":"USD","to":"JPY","bid":0.61,"ask":0.82,"price":0.71,"time_stamp":"2026-01-01T00:00:00Z"}]"""
      val service = OneFrameLive[IO](clientReturning(json), config)
      val result  = service.get(List(usdJpy)).unsafeRunSync()

      result.isRight shouldBe true
      val rates = result.getOrElse(fail())
      rates should contain key usdJpy
      rates(usdJpy).price.value shouldBe BigDecimal("0.71")
    }

    "return error when One-Frame returns an error body" in {
      val json    = """{"error":"Invalid Currency Pair"}"""
      val service = OneFrameLive[IO](clientReturning(json), config)
      val result  = service.get(List(usdJpy)).unsafeRunSync()

      result.isLeft shouldBe true
      result.left.getOrElse(fail()).msg shouldBe "Invalid Currency Pair"
    }

    "return error when response body is malformed" in {
      val service = OneFrameLive[IO](clientReturning("not json at all"), config)
      val result  = service.get(List(usdJpy)).unsafeRunSync()

      result.isLeft shouldBe true
      result.left.getOrElse(fail()).msg should include("Failed to parse response")
    }

    "return error when HTTP call fails" in {
      val failingClient = Client.fromHttpApp[IO](
        HttpApp[IO](_ => IO.raiseError(new RuntimeException("connection refused")))
      )
      val service = OneFrameLive[IO](failingClient, config)
      val result  = service.get(List(usdJpy)).unsafeRunSync()

      result.isLeft shouldBe true
      result.left.getOrElse(fail()).msg should include("connection refused")
    }
  }
}
