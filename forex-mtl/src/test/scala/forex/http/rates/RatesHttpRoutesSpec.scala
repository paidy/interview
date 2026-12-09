package forex.http.rates

import java.time.OffsetDateTime

import cats.effect.IO
import forex.domain.{ Price, Rate, Timestamp }
import forex.programs.RatesProgram
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error
import io.circe.Json
import org.http4s.{ Method, Request, Response, Status, Uri }
import org.http4s.circe._
import org.http4s.implicits._
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class RatesHttpRoutesSpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private val echoProgram = new RatesProgram[IO] {
    override def get(request: GetRatesRequest): IO[Either[Error, Rate]] =
      IO.pure(
        Right(
          Rate(
            Rate.Pair(request.from, request.to),
            Price(BigDecimal("0.71810472")),
            Timestamp(OffsetDateTime.parse("2019-01-01T00:00:00Z"))
          )
        )
      )
  }

  private def get(program: RatesProgram[IO], uri: Uri): Response[IO] =
    new RatesHttpRoutes[IO](program).routes.orNotFound.run(Request[IO](Method.GET, uri)).unsafeRunSync()

  test("GET /rates returns 200 with the rate for the requested pair as JSON") {
    Given("a program that has a rate for any pair")
    When("a rate is requested for EUR to GBP")
    val response = get(echoProgram, uri"/rates?from=EUR&to=GBP")

    Then("the response is 200 OK")
    response.status shouldBe Status.Ok

    And("the body is the rate for EUR to GBP as JSON")
    response.as[Json].unsafeRunSync() shouldBe Json.obj(
      "from" -> Json.fromString("EUR"),
      "to" -> Json.fromString("GBP"),
      "price" -> Json.fromBigDecimal(BigDecimal("0.71810472")),
      "timestamp" -> Json.fromString("2019-01-01T00:00:00Z")
    )
  }

  test("GET /rates accepts lowercase currencies") {
    Given("a program that has a rate for any pair")
    When("a rate is requested with lowercase currency codes")
    val response = get(echoProgram, uri"/rates?from=usd&to=jpy")

    Then("the response is 200 OK")
    response.status shouldBe Status.Ok

    And("the body names the currencies in upper case")
    val json = response.as[Json].unsafeRunSync()
    json.hcursor.get[String]("from") shouldBe Right("USD")
    json.hcursor.get[String]("to") shouldBe Right("JPY")
  }

}
