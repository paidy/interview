package forex.http.rates

import java.time.OffsetDateTime

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import forex.domain.{ Price, Rate, Timestamp }
import forex.programs.rates.GetRateAlgebra
import forex.programs.rates.Protocol.GetRatesRequest
import forex.programs.rates.errors.Error
import io.circe.Json
import org.http4s.{ MediaType, Method, Request, Response, Uri }
import org.http4s.circe._
import org.http4s.implicits._
import org.scalatest.matchers.should.Matchers

trait RatesHttpRoutesFixture { this: Matchers =>

  protected val echoProgram = new GetRateAlgebra[IO] {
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

  protected def failingProgram(error: Error): GetRateAlgebra[IO] = new GetRateAlgebra[IO] {
    override def get(request: GetRatesRequest): IO[Either[Error, Rate]] =
      IO.pure(Left(error))
  }

  protected val unreachableProgram = new GetRateAlgebra[IO] {
    override def get(request: GetRatesRequest): IO[Either[Error, Rate]] =
      IO.raiseError(new IllegalStateException("the program must not be called"))
  }

  protected def getResponse(program: GetRateAlgebra[IO], uri: Uri): Response[IO] =
    new RatesHttpRoutes[IO](program).routes.orNotFound.run(Request[IO](Method.GET, uri)).unsafeRunSync()

  protected def errorMessage(response: Response[IO]): String = {
    response.contentType.map(_.mediaType) shouldBe Some(MediaType.application.json)
    val json = response.as[Json].unsafeRunSync()
    json.asObject.map(_.keys.toList) shouldBe Some(List("error"))
    val message = json.hcursor.get[String]("error").getOrElse(fail(s"no string error field in $json"))
    message should not be empty
    message
  }

}
