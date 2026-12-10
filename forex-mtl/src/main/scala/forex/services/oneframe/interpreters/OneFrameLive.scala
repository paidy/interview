package forex.services.oneframe.interpreters

import scala.concurrent.duration.FiniteDuration

import cats.data.NonEmptyList
import cats.effect.Temporal
import cats.effect.syntax.temporal._
import cats.syntax.applicative._
import cats.syntax.applicativeError._
import cats.syntax.either._
import cats.syntax.functor._
import cats.syntax.show._
import forex.config.OneFrameConfig
import forex.domain.Rate
import forex.services.oneframe.OneFrameAlgebra
import forex.services.oneframe.Protocol._
import forex.services.oneframe.errors._
import io.circe.{ CursorOp, Decoder, Json }
import org.http4s.{ Method, Request, Response, Status, Uri }
import org.http4s.circe._
import org.http4s.client.Client

class OneFrameLive[F[_]: Temporal](
    client: Client[F],
    config: OneFrameConfig,
    requestTimeout: FiniteDuration
) extends OneFrameAlgebra[F] {

  private val ratesUri: Uri = config.uri / "rates"

  private val maxRejectionLength = 200

  private val neitherShape = "Body is neither an error object nor a rates array"

  override def get(pairs: NonEmptyList[Rate.Pair]): F[Error Either NonEmptyList[Rate]] =
    client
      .run(request(pairs))
      .use(read(pairs))
      .timeout(requestTimeout)
      .handleError(e => Error.RequestFailed(e).asLeft[NonEmptyList[Rate]])

  private def request(pairs: NonEmptyList[Rate.Pair]): Request[F] =
    Request[F](Method.GET, ratesUri.withQueryParam("pair", pairs.toList.map(pair => pair.from.show + pair.to.show)))
      .putHeaders("token" -> config.token)

  private def read(pairs: NonEmptyList[Rate.Pair])(response: Response[F]): F[Error Either NonEmptyList[Rate]] =
    if (response.status != Status.Ok)
      unexpected(s"Unexpected status ${response.status.code}").pure[F]
    else
      response.attemptAs[Json].value.map {
        case Left(_)     => unexpected("Body is not valid JSON")
        case Right(json) => fromJson(pairs, json)
      }

  private def fromJson(pairs: NonEmptyList[Rate.Pair], json: Json): Error Either NonEmptyList[Rate] =
    if (json.isObject)
      errorResponseDecoder.decodeJson(json) match {
        case Right(errorResponse) => Error.Rejected(errorResponse.error.take(maxRejectionLength)).asLeft
        case Left(_)              => unexpected(neitherShape)
      }
    else if (json.isArray)
      Decoder[List[Rate]].decodeJson(json) match {
        case Right(rates)  => ratesFor(pairs, rates)
        case Left(failure) => unexpected(s"Unreadable rate at ${CursorOp.opsToPath(failure.history)}")
      }
    else unexpected(neitherShape)

  private def ratesFor(pairs: NonEmptyList[Rate.Pair], rates: List[Rate]): Error Either NonEmptyList[Rate] = {
    val ratesByPair = rates.map(rate => rate.pair -> rate).toMap
    val missing     = pairs.filterNot(ratesByPair.contains)
    if (missing.isEmpty) pairs.map(ratesByPair).asRight
    else Error.MissingPairs(missing).asLeft
  }

  private def unexpected(message: String): Error Either NonEmptyList[Rate] =
    Error.UnexpectedResponse(message).asLeft

}
