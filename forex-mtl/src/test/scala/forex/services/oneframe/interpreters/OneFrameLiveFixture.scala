package forex.services.oneframe.interpreters

import java.time.OffsetDateTime

import cats.data.NonEmptyList
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import forex.config.OneFrameConfig
import forex.domain.{ Rate, SamplePairs, Timestamp }
import forex.services.oneframe.errors.Error
import org.http4s.{ HttpApp, Response, Status }
import org.http4s.client.Client
import org.http4s.implicits._
import org.scalatest.Assertions

trait OneFrameLiveFixture extends SamplePairs { this: Assertions =>

  protected val config = OneFrameConfig(uri"http://one-frame.test:8081", "secret-token")

  protected def timestamp(value: String): Timestamp = Timestamp(OffsetDateTime.parse(value))

  protected val usdJpyJson =
    """{"from":"USD","to":"JPY","bid":0.61,"ask":0.82,"price":0.71810472617368925,
      |"time_stamp":"2026-12-09T17:05:42.69Z"}""".stripMargin
  protected val eurGbpJson =
    """{"from":"EUR","to":"GBP","bid":0.5,"ask":0.9,"price":0.85,"time_stamp":"2026-12-09T17:05:24.473Z"}"""
  protected val chfSgdJson =
    """{"from":"CHF","to":"SGD","bid":0.5,"ask":0.9,"price":1.5,"time_stamp":"2026-12-09T17:05:24.473Z"}"""

  protected val longText = "X" * 10000

  protected def clientRespondingWith(response: Response[IO]): Client[IO] =
    Client.fromHttpApp(HttpApp[IO](_ => IO.pure(response)))

  protected def clientReturning(body: String, status: Status = Status.Ok): Client[IO] =
    clientRespondingWith(Response[IO](status).withEntity(body))

  protected def getRates(client: Client[IO], pairs: NonEmptyList[Rate.Pair]): Either[Error, NonEmptyList[Rate]] =
    new OneFrameLive[IO](client, config).get(pairs).unsafeRunSync()

  protected def unexpectedResponseMessage(result: Either[Error, NonEmptyList[Rate]]): String =
    result match {
      case Left(Error.UnexpectedResponse(message)) => message
      case other                                   => fail(s"expected an unexpected response, got $other")
    }

}
