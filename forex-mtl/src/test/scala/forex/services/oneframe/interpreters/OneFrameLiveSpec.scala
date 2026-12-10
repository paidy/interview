package forex.services.oneframe.interpreters

import java.net.ConnectException
import java.time.OffsetDateTime
import java.util.concurrent.TimeoutException

import scala.concurrent.duration._

import cats.data.NonEmptyList
import cats.effect.{ IO, Ref, Resource }
import cats.effect.unsafe.implicits.global
import forex.config.OneFrameConfig
import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.oneframe.errors.Error
import fs2.Stream
import org.http4s.{ HttpApp, Method, Request, Response, Status }
import org.http4s.client.Client
import org.http4s.implicits._
import org.scalatest.GivenWhenThen
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers
import org.typelevel.ci.CIString

class OneFrameLiveSpec extends AnyFunSuite with Matchers with GivenWhenThen {

  private val config = OneFrameConfig(uri"http://one-frame.test:8081", "secret-token", 10.seconds)

  private def timestamp(value: String): Timestamp = Timestamp(OffsetDateTime.parse(value))

  private val usdJpy = Rate.Pair.of(Currency.USD, Currency.JPY).get
  private val eurGbp = Rate.Pair.of(Currency.EUR, Currency.GBP).get

  private val usdJpyJson =
    """{"from":"USD","to":"JPY","bid":0.61,"ask":0.82,"price":0.71810472617368925,
      |"time_stamp":"2026-12-09T17:05:42.69Z"}""".stripMargin
  private val eurGbpJson =
    """{"from":"EUR","to":"GBP","bid":0.5,"ask":0.9,"price":0.85,"time_stamp":"2026-12-09T17:05:24.473Z"}"""
  private val chfSgdJson =
    """{"from":"CHF","to":"SGD","bid":0.5,"ask":0.9,"price":1.5,"time_stamp":"2026-12-09T17:05:24.473Z"}"""

  private val longText = "X" * 10000

  private def clientRespondingWith(response: Response[IO]): Client[IO] =
    Client.fromHttpApp(HttpApp[IO](_ => IO.pure(response)))

  private def clientReturning(body: String, status: Status = Status.Ok): Client[IO] =
    clientRespondingWith(Response[IO](status).withEntity(body))

  private def get(client: Client[IO], pairs: NonEmptyList[Rate.Pair]): Either[Error, NonEmptyList[Rate]] =
    new OneFrameLive[IO](client, config).get(pairs).unsafeRunSync()

  private def unexpected(result: Either[Error, NonEmptyList[Rate]]): String =
    result match {
      case Left(Error.UnexpectedResponse(message)) => message
      case other                                   => fail(s"expected an unexpected response, got $other")
    }

  test("a full response returns the rates for the requested pairs in request order") {
    Given("One-Frame answers with EUR/GBP, an unrequested CHF/SGD and USD/JPY, in that order")
    val client = clientReturning(s"[$eurGbpJson,$chfSgdJson,$usdJpyJson]")

    When("rates are requested for USD/JPY and EUR/GBP")
    val result = get(client, NonEmptyList.of(usdJpy, eurGbp))

    Then("it returns exactly the requested rates, in the order requested")
    And("price and timestamp are read exactly, ignoring bid and ask")
    result shouldBe Right(
      NonEmptyList.of(
        Rate(usdJpy, Price(BigDecimal("0.71810472617368925")), timestamp("2026-12-09T17:05:42.69Z")),
        Rate(eurGbp, Price(BigDecimal("0.85")), timestamp("2026-12-09T17:05:24.473Z"))
      )
    )
  }

  test("the request is one GET to /rates with a pair parameter per pair and the configured token") {
    Given("One-Frame records the request it receives")
    val received = Ref.of[IO, Option[Request[IO]]](None).unsafeRunSync()
    val client   = Client.fromHttpApp(HttpApp[IO] { request =>
      received.set(Some(request)).as(Response[IO](Status.Ok).withEntity(s"[$usdJpyJson,$eurGbpJson]"))
    })

    When("rates are requested for USD/JPY and EUR/GBP")
    get(client, NonEmptyList.of(usdJpy, eurGbp))
    val request = received.get.unsafeRunSync().getOrElse(fail("no request was sent"))

    Then("the request is a GET to the configured host at path /rates")
    request.method shouldBe Method.GET
    request.uri.authority.map(_.renderString) shouldBe Some("one-frame.test:8081")
    request.uri.path.renderString shouldBe "/rates"

    And("it has one pair parameter per requested pair")
    request.uri.query.multiParams shouldBe Map("pair" -> List("USDJPY", "EURGBP"))

    And("it carries the token from the config")
    request.headers.get(CIString("token")).map(_.map(_.value).toList) shouldBe Some(List("secret-token"))
  }

  test("an error body returns the rejection with One-Frame's message") {
    List("Forbidden", "Invalid Currency Pair", "Quota reached").foreach { message =>
      Given(s"One-Frame answers with the error '$message'")
      When("a rate is requested")
      val result = get(clientReturning(s"""{"error":"$message"}"""), NonEmptyList.of(usdJpy))

      Then("it returns a rejection carrying that message")
      result shouldBe Left(Error.Rejected(message))
    }
  }

  test("a response missing a requested pair returns the missing pair") {
    Given("One-Frame answers with USD/JPY only")
    When("rates are requested for USD/JPY and EUR/GBP")
    val result = get(clientReturning(s"[$usdJpyJson]"), NonEmptyList.of(usdJpy, eurGbp))

    Then("it returns a missing-pairs error naming EUR/GBP")
    result shouldBe Left(Error.MissingPairs(List(eurGbp)))
  }

  test("malformed JSON returns an unexpected response") {
    Given("One-Frame answers with a body that is not JSON")
    When("a rate is requested")
    val result = get(clientReturning("[{"), NonEmptyList.of(usdJpy))

    Then("it returns an unexpected response saying the body is not JSON")
    unexpected(result) shouldBe "Body is not valid JSON"
  }

  test("JSON that is neither the rates array nor the error object returns an unexpected response") {
    List("""{"error":1}""", "null", "\"text\"").foreach { body =>
      Given(s"One-Frame answers with $body")
      When("a rate is requested")
      val result = get(clientReturning(body), NonEmptyList.of(usdJpy))

      Then("it returns an unexpected response saying the body has neither shape")
      unexpected(result) shouldBe "Body is neither an error object nor a rates array"
    }
  }

  test("a rates array with an invalid element returns an unexpected response") {
    List(
      "an element that is not an object" -> "1",
      "a very long unknown currency code" -> usdJpyJson.replace("\"USD\"", s""""$longText""""),
      "a same-currency pair" -> usdJpyJson.replace("\"JPY\"", "\"USD\""),
      "a price of zero" -> usdJpyJson.replace("0.71810472617368925", "0")
    ).foreach {
      case (description, element) =>
        Given(s"One-Frame answers with a rates array holding $description")
        When("a rate is requested")
        val message = unexpected(get(clientReturning(s"[$element]"), NonEmptyList.of(usdJpy)))

        Then("it returns an unexpected response naming an unreadable rate, without echoing the element")
        message should startWith("Unreadable rate at ")
        message should not include "XXXX"
    }
  }

  test("a status other than 200 returns an unexpected response") {
    Given("One-Frame answers with 500 and a rates array")
    When("a rate is requested")
    val result = get(clientReturning(s"[$usdJpyJson]", Status.InternalServerError), NonEmptyList.of(usdJpy))

    Then("it returns an unexpected response naming the status")
    unexpected(result) should include("500")
  }

  test("a very long error message is cut to 200 characters") {
    Given("One-Frame answers with an error message of 10000 characters")
    When("a rate is requested")
    val result = get(clientReturning(s"""{"error":"$longText"}"""), NonEmptyList.of(usdJpy))

    Then("it returns a rejection carrying the first 200 characters")
    result shouldBe Left(Error.Rejected(longText.take(200)))
  }

  test("a client that raises returns a failed request and get does not raise") {
    List(new TimeoutException("request timed out"), new ConnectException("connection refused")).foreach { exception =>
      Given(s"a client that raises ${exception.getClass.getSimpleName}")
      val client = Client[IO](_ => Resource.eval(IO.raiseError(exception)))

      When("a rate is requested")
      val result = new OneFrameLive[IO](client, config).get(NonEmptyList.of(usdJpy)).attempt.unsafeRunSync()

      Then("get does not raise and returns a failed request holding the raised exception")
      result shouldBe Right(Left(Error.RequestFailed(exception)))
    }
  }

  test("a body that fails mid-read returns a failed request and get does not raise") {
    Given("One-Frame answers 200 with a body stream that fails after the first byte")
    val exception = new RuntimeException("reset")
    val client    = Client[IO](_ =>
      Resource.pure(Response[IO](Status.Ok).withBodyStream(Stream.emit('['.toByte) ++ Stream.raiseError[IO](exception)))
    )

    When("a rate is requested")
    val result = new OneFrameLive[IO](client, config).get(NonEmptyList.of(usdJpy)).attempt.unsafeRunSync()

    Then("get does not raise and returns a failed request holding the raised exception")
    result shouldBe Right(Left(Error.RequestFailed(exception)))
  }

}
