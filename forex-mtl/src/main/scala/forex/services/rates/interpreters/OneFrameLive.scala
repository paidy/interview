package forex.services.rates.interpreters

import java.time.OffsetDateTime
import scala.concurrent.duration._
import cats.effect.{Sync, Timer}
import cats.syntax.all._
import forex.services.rates.{Algebra, errors}
import forex.services.rates.errors._
import forex.domain._
import io.circe.generic.auto._
import org.http4s.client.Client
import org.http4s._
import org.http4s.client.dsl.Http4sClientDsl

case class OneFrameItem(from: String, to: String, bid: Double, ask: Double, price: Double, time_stamp: String)

class OneFrameLive[F[_]: Sync: Timer](baseUrl: String, token: String, client: Client[F], maxRetries: Int = 3) extends Algebra[F] with Http4sClientDsl[F] {

  private def buildUri(pair: Seq[Rate.Pair]): Uri = {
    val queryString = pair
      .map(r => "pair="+s"${r.from.toString}${r.to.toString}".toUpperCase)
      .mkString("&")
    Uri.unsafeFromString(s"$baseUrl/rates?$queryString")
  }

  private def parseOneFrame(jsonStr: String): Either[String, Seq[Rate]] = {
    io.circe.parser.parse(jsonStr).flatMap(_.as[Seq[OneFrameItem]]).left.map(_.getMessage).map { items =>
      items.map { i =>
        val from = Currency.fromString(i.from)
        val to = Currency.fromString(i.to)
        val ts = try OffsetDateTime.parse(i.time_stamp) catch { case _: Throwable => OffsetDateTime.now }
        Rate(Rate.Pair(from, to), Price(BigDecimal(i.price)), Timestamp(ts))
      }
    }
  }

  private def attemptFetch(pair: Seq[Rate.Pair]): F[Either[String, Seq[Rate]]] = {
    val uri = buildUri(pair)
    val req = Request[F](Method.GET, uri).withHeaders(Headers(Header.Raw(org.typelevel.ci.CIString("token"), token)))
    client.expect[String](req).attempt.map {
      case Left(err) => Left(s"http-client-error:${err.getMessage}")
      case Right(body) => parseOneFrame(body)
    }
  }

  private def withRetry(pair: Seq[Rate.Pair], retriesLeft: Int, delay: FiniteDuration): F[Either[String, Seq[Rate]]] = {
    attemptFetch(pair).flatMap {
      case Right(r) => Sync[F].pure(Right(r))
      case Left(_) if retriesLeft > 0 =>
        Timer[F].sleep(delay) *> withRetry(pair, retriesLeft - 1, delay * 2)
      case Left(err) => Sync[F].pure(Left(err))
    }
  }

  override def get(pair: Rate.Pair): F[errors.CustomError Either Rate] = {
    withRetry(Seq(pair), maxRetries - 1, 1.second)
      .map(_.leftMap(msg => CustomError.OneFrameLookupFailed(msg)))
      .map(_.flatMap {
        case seq if seq.nonEmpty => Right(seq.head)
        case _ => Left(CustomError.OneFrameLookupFailed("No rate returned"))
      })
  }

  def getSeq(pair: Seq[Rate.Pair]): F[CustomError Either Seq[Rate]] = {
    withRetry(pair, maxRetries - 1, 1.second)
      .map(_.leftMap(msg => CustomError.OneFrameLookupFailed(msg)))
      .map(_.flatMap {
        case seq if seq.nonEmpty => Right(seq)
        case _ => Left(CustomError.OneFrameLookupFailed("No rate returned"))
      })
      .map(ell => {
        println(ell)
        ell
      })
  }
}