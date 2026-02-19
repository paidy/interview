package forex.services.s3

import cats.effect.Sync
import forex.config.S3Config
import forex.domain.{ Currency, Price, Rate, Timestamp }
import io.circe._
import io.circe.syntax._
import io.circe.parser.decode
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.{ deriveConfiguredDecoder, deriveConfiguredEncoder }
import org.slf4j.LoggerFactory
import software.amazon.awssdk.auth.credentials.{ AnonymousCredentialsProvider, DefaultCredentialsProvider }
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model._

import java.net.URI
import scala.jdk.CollectionConverters._
import scala.util.Try

/**
 * S3-backed rate storage.
 *
 * Stores rates JSON in an S3 object with the One-Frame API timestamp
 * in object metadata (x-amz-meta-rates-timestamp).
 */
trait S3RatesClient[F[_]] {
  /** Get rates + metadata timestamp. Returns None if object doesn't exist. */
  def getRates(): F[Option[(List[Rate], String)]]

  /** Write rates JSON + metadata timestamp to S3. */
  def setRates(rates: List[Rate], timestamp: String): F[Unit]

  /** HEAD-only check: return metadata timestamp without downloading body. */
  def getTimestamp(): F[Option[String]]
}

object S3RatesClient {

  private implicit val configuration: Configuration = Configuration.default

  private implicit val currencyEncoder: Encoder[Currency] =
    Encoder.instance[Currency](c => Json.fromString(Currency.show.show(c)))

  private implicit val currencyDecoder: Decoder[Currency] =
    Decoder.instance[Currency] { cursor =>
      cursor.as[String].flatMap { str =>
        Currency.fromString(str) match {
          case Some(c) => Right(c)
          case None => Left(DecodingFailure(s"Invalid currency: $str", cursor.history))
        }
      }
    }

  private implicit val priceEncoder: Encoder[Price] =
    Encoder[BigDecimal].contramap(_.value)

  private implicit val priceDecoder: Decoder[Price] =
    Decoder[BigDecimal].map(Price.apply)

  private implicit val timestampEncoder: Encoder[Timestamp] =
    Encoder[String].contramap(_.value.toString)

  private implicit val timestampDecoder: Decoder[Timestamp] =
    Decoder[String].map(s => Timestamp(java.time.OffsetDateTime.parse(s)))

  private implicit val pairEncoder: Encoder[Rate.Pair] =
    deriveConfiguredEncoder[Rate.Pair]

  private implicit val pairDecoder: Decoder[Rate.Pair] =
    deriveConfiguredDecoder[Rate.Pair]

  private implicit val rateEncoder: Encoder[Rate] =
    deriveConfiguredEncoder[Rate]

  private implicit val rateDecoder: Decoder[Rate] =
    deriveConfiguredDecoder[Rate]

  private val logger = LoggerFactory.getLogger(getClass)

  def make[F[_]: Sync](config: S3Config): S3RatesClient[F] = {
    val clientBuilder = S3Client.builder()
      .region(Region.of(config.region))

    val client = if (config.endpoint.nonEmpty) {
      clientBuilder
        .endpointOverride(URI.create(config.endpoint))
        .forcePathStyle(true)
        .credentialsProvider(AnonymousCredentialsProvider.create())
        .build()
    } else {
      clientBuilder
        .credentialsProvider(DefaultCredentialsProvider.create())
        .build()
    }

    new S3RatesClient[F] {

      override def getRates(): F[Option[(List[Rate], String)]] =
        Sync[F].delay {
          Try {
            val resp = client.getObject(
              GetObjectRequest.builder()
                .bucket(config.bucket)
                .key(config.key)
                .build()
            )
            val body = new String(resp.readAllBytes(), "UTF-8")
            val timestamp = resp.response().metadata().asScala.getOrElse("rates-timestamp", "")
            resp.close()
            decode[List[Rate]](body) match {
              case Right(rates) => Some((rates, timestamp))
              case Left(err) =>
                logger.error(s"Failed to decode rates JSON from S3: ${err.getMessage}")
                None
            }
          }.recover {
            case _: NoSuchKeyException =>
              logger.info("No rates object in S3 (cold start)")
              None
          }.get
        }

      override def setRates(rates: List[Rate], timestamp: String): F[Unit] =
        Sync[F].delay {
          val json = rates.asJson.noSpaces
          val metadata = Map("rates-timestamp" -> timestamp).asJava
          client.putObject(
            PutObjectRequest.builder()
              .bucket(config.bucket)
              .key(config.key)
              .metadata(metadata)
              .contentType("application/json")
              .build(),
            RequestBody.fromString(json)
          )
          ()
        }

      override def getTimestamp(): F[Option[String]] =
        Sync[F].delay {
          Try {
            val resp = client.headObject(
              HeadObjectRequest.builder()
                .bucket(config.bucket)
                .key(config.key)
                .build()
            )
            resp.metadata().asScala.get("rates-timestamp")
          }.recover {
            case _: NoSuchKeyException => None
          }.get
        }
    }
  }
}
