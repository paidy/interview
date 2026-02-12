package forex.services.cache

import cats.effect.{ ContextShift, IO, Timer }
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import scala.concurrent.ExecutionContext

class InMemoryCacheClientSpec extends AnyWordSpec with Matchers {

  implicit val cs: ContextShift[IO] = IO.contextShift(ExecutionContext.global)
  implicit val timer: Timer[IO]     = IO.timer(ExecutionContext.global)

  def createClient: IO[CacheClient[IO]] = InMemoryCacheClient[IO]

  "InMemoryCacheClient" should {
    "store and retrieve a value" in {
      val result = (for {
        client <- createClient
        _      <- client.set("key1", "value1")
        v      <- client.get("key1")
      } yield v).unsafeRunSync()

      result shouldBe Some("value1")
    }

    "return None for missing key" in {
      val result = (for {
        client <- createClient
        v      <- client.get("missing")
      } yield v).unsafeRunSync()

      result shouldBe None
    }

    "return None for expired key" in {
      val result = (for {
        client <- createClient
        _      <- client.set("key1", "value1", 0)
        _      <- IO.sleep(scala.concurrent.duration.FiniteDuration(50, "ms"))
        v      <- client.get("key1")
      } yield v).unsafeRunSync()

      result shouldBe None
    }

    "include expired keys in keys" in {
      val result = (for {
        client <- createClient
        _      <- client.set("key1", "value1", 0)
        _      <- IO.sleep(scala.concurrent.duration.FiniteDuration(50, "ms"))
        ks     <- client.keys
      } yield ks).unsafeRunSync()

      result should contain("key1")
    }
  }
}
