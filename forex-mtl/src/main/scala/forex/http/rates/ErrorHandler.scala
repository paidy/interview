package forex.http
package rates

import cats.effect.Sync
import cats.syntax.applicative._
import cats.syntax.applicativeError._
import forex.programs.rates.errors.{ Error => ProgramError }
import io.circe.Json
import org.http4s.{ Response, Status }
import org.http4s.circe.jsonEncoder
import org.slf4j.LoggerFactory

object ErrorHandler {

  private val logger = LoggerFactory.getLogger(getClass)

  private def errorResponse[F[_]: Sync](status: Status, msg: String): F[Response[F]] =
    Response[F](status).withEntity(Json.obj("error" -> Json.fromString(msg))).pure[F]

  def getRates[F[_]: Sync](result: F[Response[F]]): F[Response[F]] =
    result.handleErrorWith {
      case e: ProgramError.RateLookupFailed =>
        logger.error(s"Rate lookup failed: ${e.msg}")
        errorResponse(Status.BadGateway, e.msg)
      case e: IllegalArgumentException =>
        logger.warn(s"Invalid input: ${e.getMessage}")
        errorResponse(Status.BadRequest, e.getMessage)
      case e =>
        logger.error(s"Unexpected error: ${e.getMessage}", e)
        errorResponse(Status.InternalServerError, "Internal server error")
    }
}
