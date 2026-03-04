package forex.http.rates

import cats.effect.{ ContextShift, IO }
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.programs.rates.errors.{ Error => ProgramError }
import forex.programs.rates.{ Algebra => RatesProgramAlgebra }
import org.http4s._
import org.http4s.implicits._
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import scala.concurrent.ExecutionContext

class RatesHttpRoutesSpec extends AnyFlatSpec with Matchers {

  implicit val cs: ContextShift[IO] = IO.contextShift(ExecutionContext.global)

  private val usd = Currency.fromString("USD").toOption.get
  private val jpy = Currency.fromString("JPY").toOption.get

  private val stubRate = Rate(Rate.Pair(usd, jpy), Price(BigDecimal("0.7")), Timestamp.now)

  private val successProgram: RatesProgramAlgebra[IO] = _ => IO.pure(Right(stubRate))

  private def routes(program: RatesProgramAlgebra[IO]): HttpApp[IO] =
    new RatesHttpRoutes[IO](program).routes.orNotFound

  private def run(app: HttpApp[IO], req: Request[IO]): Response[IO] =
    app.run(req).unsafeRunSync()

  // ---- missing params ----

  "GET /rates" should "return 400 when 'from' is missing" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?to=JPY"))
    resp.status shouldBe Status.BadRequest
  }

  it should "return 400 when 'to' is missing" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?from=USD"))
    resp.status shouldBe Status.BadRequest
  }

  it should "return 400 when both params are missing" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates"))
    resp.status shouldBe Status.BadRequest
  }

  // ---- invalid currency ----

  it should "return 400 for an invalid 'from' currency" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?from=XXX&to=JPY"))
    resp.status shouldBe Status.BadRequest
  }

  it should "return 400 for an invalid 'to' currency" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?from=USD&to=XXX"))
    resp.status shouldBe Status.BadRequest
  }

  // ---- same currency ----

  it should "return 200 with price 1.0 when from == to" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?from=USD&to=USD"))
    resp.status shouldBe Status.Ok
    val body = resp.as[String].unsafeRunSync()
    body should include("1.0")
  }

  // ---- happy path ----

  it should "return 200 for a valid currency pair" in {
    val resp = run(routes(successProgram), Request[IO](Method.GET, uri"/rates?from=USD&to=JPY"))
    resp.status shouldBe Status.Ok
  }

  // ---- program errors ----

  it should "return 502 when the rate service is unavailable" in {
    val program: RatesProgramAlgebra[IO] = _ => IO.pure(Left(ProgramError.RateServiceUnavailable("upstream down")))
    val resp                             = run(routes(program), Request[IO](Method.GET, uri"/rates?from=USD&to=JPY"))
    resp.status shouldBe Status.BadGateway
  }

  it should "return 500 when rate lookup fails" in {
    val program: RatesProgramAlgebra[IO] = _ => IO.pure(Left(ProgramError.RateLookupFailed("not found")))
    val resp                             = run(routes(program), Request[IO](Method.GET, uri"/rates?from=USD&to=JPY"))
    resp.status shouldBe Status.InternalServerError
  }
}
