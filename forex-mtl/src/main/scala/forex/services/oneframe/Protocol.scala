package forex.services.oneframe

import java.time.OffsetDateTime

import forex.domain.{ Currency, Price, Rate, Timestamp }
import io.circe.{ Decoder, DecodingFailure }
import io.circe.generic.semiauto.deriveDecoder

private[oneframe] object Protocol {

  final case class ErrorResponse(
      error: String
  )

  val errorResponseDecoder: Decoder[ErrorResponse] =
    deriveDecoder[ErrorResponse]

  implicit val currencyDecoder: Decoder[Currency] =
    Decoder[String].emap(code => Currency.withNameOption(code).toRight("Unknown currency"))

  private val positivePriceDecoder: Decoder[BigDecimal] =
    Decoder[BigDecimal].ensure(_ > 0, "Price must be positive")

  implicit val rateDecoder: Decoder[Rate] =
    Decoder.instance { cursor =>
      for {
        from      <- cursor.get[Currency]("from")
        to        <- cursor.get[Currency]("to")
        pair      <- Rate.Pair.of(from, to).toRight(DecodingFailure("Same currency pair", cursor.history))
        price     <- cursor.get("price")(positivePriceDecoder)
        timestamp <- cursor.get[OffsetDateTime]("time_stamp")
      } yield Rate(pair, Price(price), Timestamp(timestamp))
    }

}
