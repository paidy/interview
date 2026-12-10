package forex.http.rates

import java.time.OffsetDateTime

import scala.concurrent.duration._

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import forex.domain.{ Price, Rate, Timestamp }
import forex.programs.RatesProgram
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error
import io.circe.Json
import org.http4s.{ MediaType, Method, Request, Response, Status, Uri }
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
            request.pair,
            Price(BigDecimal("0.71810472")),
            Timestamp(OffsetDateTime.parse("2019-01-01T00:00:00Z"))
          )
        )
      )
  }

  private def failingProgram(error: Error): RatesProgram[IO] = new RatesProgram[IO] {
    override def get(request: GetRatesRequest): IO[Either[Error, Rate]] =
      IO.pure(Left(error))
  }

  private val unreachableProgram = new RatesProgram[IO] {
    override def get(request: GetRatesRequest): IO[Either[Error, Rate]] =
      IO.raiseError(new IllegalStateException("the program must not be called"))
  }

  private def get(program: RatesProgram[IO], uri: Uri): Response[IO] =
    new RatesHttpRoutes[IO](program).routes.orNotFound.run(Request[IO](Method.GET, uri)).unsafeRunSync()

  private def errorMessage(response: Response[IO]): String = {
    response.contentType.map(_.mediaType) shouldBe Some(MediaType.application.json)
    val json = response.as[Json].unsafeRunSync()
    json.asObject.map(_.keys.toList) shouldBe Some(List("error"))
    val message = json.hcursor.get[String]("error").getOrElse(fail(s"no string error field in $json"))
    message should not be empty
    message
  }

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

  test("an unknown from currency returns 400") {
    Given("a program that has a rate for any pair")
    When("a rate is requested with an unknown from currency")
    val response = get(echoProgram, uri"/rates?from=XYZ&to=JPY")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names the unknown currency and the from parameter")
    val message = errorMessage(response)
    message should include("XYZ")
    message should include("'from'")
  }

  test("an unknown to currency returns 400") {
    Given("a program that has a rate for any pair")
    When("a rate is requested with an unknown to currency")
    val response = get(echoProgram, uri"/rates?from=USD&to=XYZ")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names the unknown currency and the to parameter")
    val message = errorMessage(response)
    message should include("XYZ")
    message should include("'to'")
  }

  test("two unknown currencies are both reported") {
    Given("a program that has a rate for any pair")
    When("a rate is requested with unknown from and to currencies")
    val response = get(echoProgram, uri"/rates?from=ABC&to=XYZ")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names each unknown currency with its parameter")
    val message = errorMessage(response)
    message should include("'ABC' for query parameter 'from'")
    message should include("'XYZ' for query parameter 'to'")
  }

  test("a missing from returns 400") {
    Given("a program that has a rate for any pair")
    When("a rate is requested without a from parameter")
    val response = get(echoProgram, uri"/rates?to=JPY")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names the missing from parameter")
    errorMessage(response) should include("'from'")
  }

  test("a missing to returns 400") {
    Given("a program that has a rate for any pair")
    When("a rate is requested without a to parameter")
    val response = get(echoProgram, uri"/rates?from=USD")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names the missing to parameter")
    errorMessage(response) should include("'to'")
  }

  test("no query parameters returns 400 naming both") {
    Given("a program that has a rate for any pair")
    When("a rate is requested without any parameters")
    val response = get(echoProgram, uri"/rates")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names both missing parameters")
    val message = errorMessage(response)
    message should include("'from'")
    message should include("'to'")
  }

  test("an empty currency value returns 400") {
    Given("a program that has a rate for any pair")
    When("a rate is requested with an empty from value")
    val response = get(echoProgram, uri"/rates?from=&to=JPY")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error names the from parameter")
    errorMessage(response) should include("'from'")
  }

  test("the same currency for from and to returns 400 without reaching the program") {
    Given("a program that fails the test if it is called")
    When("a rate is requested from USD to USD")
    val response = get(unreachableProgram, uri"/rates?from=USD&to=USD")

    Then("the response is 400 Bad Request")
    response.status shouldBe Status.BadRequest

    And("the error says the currencies must be different and names the currency")
    val message = errorMessage(response)
    message should include("different")
    message should include("USD")
  }

  test("no rate available yet returns 503 saying so") {
    Given("a program that has no rate yet")
    val program = failingProgram(Error.RateNotAvailableYet)

    When("a rate is requested for USD to JPY")
    val response = get(program, uri"/rates?from=USD&to=JPY")

    Then("the response is 503 Service Unavailable")
    response.status shouldBe Status.ServiceUnavailable

    And("the error says rates are not available yet")
    errorMessage(response) should include("not available yet")
  }

  test("a stale rate returns 503 with its age in seconds") {
    Given("a program whose latest rate is 437 seconds old")
    val program = failingProgram(Error.StaleRate(437.seconds))

    When("a rate is requested for USD to JPY")
    val response = get(program, uri"/rates?from=USD&to=JPY")

    Then("the response is 503 Service Unavailable")
    response.status shouldBe Status.ServiceUnavailable

    And("the error says the rate is too old and gives its age in seconds")
    val message = errorMessage(response)
    message should include("too old")
    message should include("437 seconds")
  }

}
