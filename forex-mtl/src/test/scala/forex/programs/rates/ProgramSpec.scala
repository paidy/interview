package forex.programs.rates

import java.util.concurrent.atomic.AtomicInteger
import cats.effect.{ ContextShift, IO, Timer }
import cats.instances.list._
import cats.syntax.parallel._
import forex.domain._
import forex.services.cache.{ InMemoryCacheClient, RatesCache }
import forex.services.rates.{ Algebra => RatesAlgebra }
import forex.services.rates.errors.{ Error => ServiceError }
import org.scalatest.matchers.should.Matchers
import org.scalatest.wordspec.AnyWordSpec

import java.time.OffsetDateTime
import scala.concurrent.ExecutionContext

class ProgramSpec extends AnyWordSpec with Matchers {

  implicit val cs: ContextShift[IO] = IO.contextShift(ExecutionContext.global)
  implicit val timer: Timer[IO]     = IO.timer(ExecutionContext.global)

  private val usdJpy = Rate.Pair(Currency("USD"), Currency("JPY"))

  private val testRate = Rate(
    usdJpy,
    Price(BigDecimal("110.5")),
    Timestamp(OffsetDateTime.parse("2026-01-01T00:00:00Z"))
  )

  private def setup(
      response: ServiceError Either Map[Rate.Pair, Rate]
  ): IO[(Algebra[IO], RatesCache[IO])] =
    for {
      cacheClient <- InMemoryCacheClient[IO]
      cache        = RatesCache[IO](cacheClient)
      service: RatesAlgebra[IO] = (_: List[Rate.Pair]) => IO.pure(response)
      program     <- Program[IO](service, cache)
    } yield (program, cache)

  "Program.get" should {
    "fetch from service on cache miss and cache the result" in {
      val (result, cached) = (for {
        pc          <- setup(Right(Map(usdJpy -> testRate)))
        (prog, cache) = pc
        result      <- prog.get(Protocol.GetRatesRequest(Currency("USD"), Currency("JPY")))
        cached      <- cache.get(usdJpy)
      } yield (result, cached)).unsafeRunSync()

      result shouldBe Right(testRate)
      cached shouldBe Some(testRate)
    }

    "include seed pairs in first fetch" in {
      var fetchedPairs: List[Rate.Pair] = Nil // scalafix:ok
      val trackingService: RatesAlgebra[IO] = (pairs: List[Rate.Pair]) => {
        fetchedPairs = pairs
        IO.pure(Right(pairs.map(p => p -> testRate.copy(pair = p)).toMap))
      }

      (for {
        cacheClient <- InMemoryCacheClient[IO]
        cache        = RatesCache[IO](cacheClient)
        program     <- Program[IO](trackingService, cache)
        _           <- program.get(Protocol.GetRatesRequest(Currency("USD"), Currency("JPY")))
      } yield ()).unsafeRunSync()

      fetchedPairs.size should be >= Rate.seedPairs.size
      fetchedPairs should contain(usdJpy)
    }

    "only call service once for concurrent requests on cache miss" in {
      val callCount = new AtomicInteger(0)
      val slowService: RatesAlgebra[IO] = (pairs: List[Rate.Pair]) => {
        callCount.incrementAndGet()
        IO.sleep(scala.concurrent.duration.FiniteDuration(100, "ms")) *>
          IO.pure(Right(pairs.map(p => p -> testRate.copy(pair = p)).toMap))
      }

      val count = (for {
        cacheClient <- InMemoryCacheClient[IO]
        cache        = RatesCache[IO](cacheClient)
        program     <- Program[IO](slowService, cache)
        req          = program.get(Protocol.GetRatesRequest(Currency("USD"), Currency("JPY")))
        _           <- (1 to 5).toList.parTraverse(_ => req)
      } yield callCount.get()).unsafeRunSync()

      count shouldBe 1
    }
  }
}
