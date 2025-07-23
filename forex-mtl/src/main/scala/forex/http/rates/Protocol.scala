package forex.http.rates

import forex.domain._
import io.circe._
import io.circe.generic.semiauto._
import cats.syntax.show._

object Protocol {

  final case class GetApiResponse(
      from: Currency,
      to: Currency,
      bid: Price,
      ask: Price,
      price: Price,
      timestamp: Timestamp
  )

  final case class GetApiResponses(rates: List[GetApiResponse])

  implicit val currencyEncoder: Encoder[Currency] =
    Encoder.instance[Currency] { currency =>
      Json.fromString(currency.show)
    }

  implicit val currencyDecoder: Decoder[Currency] = Decoder.decodeString.map(Currency.fromString)
  implicit val priceEncoder: Encoder[Price] = Encoder.instance(p => Json.fromBigDecimal(p.value))
  implicit val priceDecoder: Decoder[Price] = Decoder.decodeBigDecimal.map(Price(_))
  implicit val timestampEncoder: Encoder[Timestamp] = Encoder.instance(t => Json.fromString(t.value.toString))
  implicit val timestampDecoder: Decoder[Timestamp] = Decoder.decodeString.map(s => Timestamp(java.time.OffsetDateTime.parse(s)))

  implicit val GetApiResponseEncoder: Encoder[GetApiResponse] = deriveEncoder[GetApiResponse]
  implicit val GetApiResponseDecoder: Decoder[GetApiResponse] = deriveDecoder[GetApiResponse]
  implicit val GetApiResponsesEncoder: Encoder[GetApiResponses] = deriveEncoder[GetApiResponses]
}
