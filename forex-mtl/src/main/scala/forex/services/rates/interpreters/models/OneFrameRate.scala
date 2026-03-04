package forex.services.rates.interpreters.models

import io.circe.Decoder
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.deriveConfiguredDecoder

/**
  * OneFrame Service Response object
  */
private[interpreters] case class OneFrameRate(
    from: String,
    to: String,
    bid: BigDecimal,
    ask: BigDecimal,
    price: BigDecimal,
    timeStamp: String
)

private[interpreters] object OneFrameRate {
  implicit val cfg: Configuration             = Configuration.default.withSnakeCaseMemberNames
  implicit val decoder: Decoder[OneFrameRate] = deriveConfiguredDecoder[OneFrameRate]
}
