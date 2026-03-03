package forex.services.rates.interpreters.models

import io.circe.Decoder
import io.circe.generic.semiauto.deriveDecoder

private[interpreters] case class OneFrameError(error: String)

private[interpreters] object OneFrameError {
  implicit val decoder: Decoder[OneFrameError] = deriveDecoder[OneFrameError]
}
