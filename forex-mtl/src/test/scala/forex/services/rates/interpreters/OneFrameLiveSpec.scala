package forex.services.rates.interpreters

import cats.effect.concurrent.Ref
import cats.effect.{ ContextShift, IO, Resource, Timer }
import forex.config.RateServiceConfig
import forex.domain.{ Currency, Rate }
import forex.services.rates.errors.Error
import org.http4s.client.Client
import org.http4s.{ Response, Status }
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import scala.concurrent.ExecutionContext
import scala.concurrent.duration._

class OneFrameLiveSpec extends AnyFlatSpec with Matchers {

  implicit val cs: ContextShift[IO] = IO.contextShift(ExecutionContext.global)
  implicit val timer: Timer[IO]     = IO.timer(ExecutionContext.global)

  private val config = RateServiceConfig(
    host = "localhost",
    port = 8080,
    timeout = 10.seconds,
    retry = 0,
    token = "test-token"
  )

  private val usd  = Currency.fromString("USD").toOption.get
  private val jpy  = Currency.fromString("JPY").toOption.get
  private val pair = Rate.Pair(usd, jpy)

  // OneFrame returns snake_case keys: time_stamp
  private val validBody =
    """[{"from":"USD","to":"JPY","bid":0.5,"ask":0.6,"price":0.7,"time_stamp":"2026-01-01T00:00:00+00:00"}]"""

  private val forbiddenBody  = """{"error":"Forbidden"}"""
  private val quotaBody      = """{"error":"Quota reached"}"""
  private val unknownErrBody = """{"error":"Something went wrong"}"""
  private val garbageBody    = """not json at all"""

  private def stubClient(body: String, counter: Ref[IO, Int]): Client[IO] =
    Client[IO] { _ =>
      Resource.eval(
        counter.update(_ + 1).as(Response[IO](Status.Ok).withEntity(body))
      )
    }

  private def failingClient: Client[IO] =
    Client[IO] { _ =>
      Resource.eval(IO.raiseError(new java.io.IOException("Connection refused")))
    }

  // ---- happy path ----

  "OneFrameLive.get" should "return a rate for a valid currency pair" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(validBody, counter), config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync().isRight shouldBe true
  }

  it should "call the upstream only once for two requests within TTL" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(validBody, counter), config)
      _ <- service.get(pair)
      _ <- service.get(pair)
      count <- counter.get
    } yield count

    result.unsafeRunSync() shouldBe 1
  }

  // ---- error decoding ----

  it should "return OneFrameLookupFailed when OneFrame returns Forbidden" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(forbiddenBody, counter), config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync() shouldBe Left(Error.OneFrameLookupFailed("Service token invalid"))
  }

  it should "return OneFrameServiceUnavailable when OneFrame quota is reached" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(quotaBody, counter), config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync() shouldBe Left(
      Error.OneFrameServiceUnavailable("Rate service temporarily unavailable, try again later")
    )
  }

  it should "return OneFrameLookupFailed for an unknown error body from OneFrame" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(unknownErrBody, counter), config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync() match {
      case Left(_: Error.OneFrameLookupFailed) => succeed
      case other                               => fail(s"Expected OneFrameLookupFailed, got $other")
    }
  }

  it should "return OneFrameLookupFailed when the response body is not valid JSON" in {
    val result = for {
      counter <- Ref.of[IO, Int](0)
      service <- OneFrameLive[IO](stubClient(garbageBody, counter), config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync() match {
      case Left(_: Error.OneFrameLookupFailed) => succeed
      case other                               => fail(s"Expected OneFrameLookupFailed, got $other")
    }
  }

  // ---- network failure ----

  it should "return OneFrameServiceUnavailable when the upstream is unreachable" in {
    val result = for {
      service <- OneFrameLive[IO](failingClient, config)
      rate <- service.get(pair)
    } yield rate

    result.unsafeRunSync() shouldBe Left(Error.OneFrameServiceUnavailable("Rate service unavailable"))
  }
}
