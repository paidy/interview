package forex.http.clients

import cats.data.NonEmptyList
import scala.util.control.NoStackTrace
import org.http4s.client.Client
import org.http4s.Uri
import cats.syntax.all._
import forex.config.OneFrameConfig
import org.http4s.circe.CirceEntityDecoder._
import io.circe
import cats.effect.Concurrent
import org.http4s.Request
import org.http4s.headers.Authorization
import org.http4s.AuthScheme
import org.http4s.Credentials
import org.http4s.Headers

trait OneTimeClient[F[_]] {
  def getRates(pairs: NonEmptyList[(String, String)]): F[OneTimeClient.Error Either NonEmptyList[OneTimeClient.Rate]]
}

object OneTimeClient {
  final case class Rate(from: String, to: String, bid: BigDecimal, ask: BigDecimal, price: BigDecimal)

  object Rate {
    implicit val decoder: io.circe.Decoder[Rate] = io.circe.generic.semiauto.deriveDecoder[Rate]
  }

  sealed trait Error extends NoStackTrace
  object Error {
    final case class Network(cause: Throwable) extends Error // connection refused, timeout
    final case class UnexpectedStatus(status: Int, body: String) extends Error // 4xx/5xx
    final case class DecodeFailure(reason: String) extends Error // 2xx but unparseable
  }

  def make[F[_]: Concurrent](cfg: OneFrameConfig, client: Client[F]): F[OneTimeClient[F]] = Uri
    .fromString(s"${cfg.protocol}://${cfg.host}:${cfg.port}")
    .liftTo[F]
    .map { baseUri =>
      new OneTimeClient[F] {
        def getRates(pairs: NonEmptyList[(String, String)]): F[Either[Error, NonEmptyList[Rate]]] =
          client
            .expect[NonEmptyList[Rate]](
              Request[F](
                uri = (baseUri / "rates")
                  .setQueryParams(Map("pair" -> pairs.map { case (f, t) => s"$f$t" }.toList)),
                headers = Headers(Authorization(Credentials.Token(AuthScheme.Bearer, cfg.token)))
              )
            )
            .attemptT
            .leftMap[Error] {
              case e: circe.Error                        => Error.DecodeFailure(e.getMessage)
              case e: org.http4s.client.UnexpectedStatus =>
                Error.UnexpectedStatus(e.status.code, e.status.reason)
              case e => Error.Network(e)
            }
            .value
      }
    }

}
