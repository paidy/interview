package forex.programs.rates

import java.time.OffsetDateTime

import scala.concurrent.duration._

import cats.data.NonEmptyList
import cats.effect.{ IO, Outcome, Ref }
import cats.effect.testkit.TestControl
import cats.effect.unsafe.implicits.global
import cats.syntax.traverse._
import forex.config.RatesConfig
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.{ OneFrameService, RatesServices }
import forex.services.oneframe.errors.Error
import org.scalatest.Assertions
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.noop.NoOpLogger

trait RefreshRatesProgramFixture { this: Assertions =>

  protected implicit val logger: Logger[IO] = NoOpLogger[IO]

  protected case class Answer(succeeds: Boolean, takes: FiniteDuration)

  protected val ok                             = Answer(succeeds = true, takes = Duration.Zero)
  protected val failed                         = Answer(succeeds = false, takes = Duration.Zero)
  protected def okAfter(takes: FiniteDuration) = Answer(succeeds = true, takes = takes)

  protected val usdJpy = Rate.Pair.of(Currency.USD, Currency.JPY).get
  protected val eurGbp = Rate.Pair.of(Currency.EUR, Currency.GBP).get

  protected val timestamp                = Timestamp(OffsetDateTime.parse("2026-12-09T17:05:24Z"))
  protected def rateFor(pair: Rate.Pair) = Rate(pair, Price(BigDecimal("0.71")), timestamp)
  protected val bothRatesStored          = List(Some(rateFor(usdJpy)), Some(rateFor(eurGbp)))
  protected val nothingStored            = List(None, None)
  protected val failure                  = Error.Rejected("Quota reached")

  protected val interval   = 4.minutes
  protected val retryDelay = 30.seconds

  // TestControl's clock starts at zero; a later start tells ticks counted from it apart from multiples of the interval.
  protected val startDelay = 100.seconds

  protected def ratesConfig(
      maxAge: FiniteDuration = 5.minutes,
      maxRetries: Int = 1,
      dailyQuota: Int = 1000
  ): RatesConfig =
    RatesConfig.of(maxAge, interval, 10.seconds, maxRetries, retryDelay, dailyQuota).fold(fail(_), identity)

  protected class ScriptedOneFrame(
      startedAt: FiniteDuration,
      script: Ref[IO, List[Answer]],
      calledAt: Ref[IO, Vector[FiniteDuration]]
  ) extends OneFrameService[IO] {

    def calls: IO[Vector[FiniteDuration]] = calledAt.get

    override def get(pairs: NonEmptyList[Rate.Pair]): IO[Either[Error, NonEmptyList[Rate]]] =
      for {
        now <- IO.monotonic
        _   <- calledAt.update(_ :+ (now - startedAt))
        answer <- script.modify {
                   case Nil          => (Nil, failed)
                   case next :: rest => (rest, next)
                 }
        _ <- IO.sleep(answer.takes)
      } yield if (answer.succeeds) Right(pairs.map(rateFor)) else Left(failure)
  }

  protected def run[A](config: RatesConfig, script: Answer*)(
      use: RefreshRatesAlgebra[IO] => IO[A]
  ): (A, Vector[FiniteDuration], List[Option[Rate]]) =
    TestControl
      .executeEmbed(
        for {
          _         <- IO.sleep(startDelay)
          startedAt <- IO.monotonic
          answers   <- Ref.of[IO, List[Answer]](script.toList)
          calledAt  <- Ref.of[IO, Vector[FiniteDuration]](Vector.empty)
          oneFrame  = new ScriptedOneFrame(startedAt, answers, calledAt)
          cache     <- RatesServices.emptyInMemory[IO]
          program   <- RefreshRatesProgram.make[IO](oneFrame, cache, NonEmptyList.of(usdJpy, eurGbp), config)
          result    <- use(program)
          calls     <- oneFrame.calls
          stored    <- List(usdJpy, eurGbp).traverse(cache.get)
        } yield (result, calls, stored)
      )
      .unsafeRunSync()

  protected def refreshForeverFor(duration: FiniteDuration)(
      program: RefreshRatesAlgebra[IO]
  ): IO[Outcome[IO, Throwable, Nothing]] =
    for {
      fiber   <- program.refreshForever.start
      _       <- IO.sleep(duration)
      _       <- fiber.cancel
      outcome <- fiber.join
    } yield outcome

}
