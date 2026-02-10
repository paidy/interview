package forex.services.cache

import cats.effect.{ Clock, Sync }
import cats.effect.concurrent.Ref
import cats.syntax.flatMap._
import cats.syntax.functor._

import java.util.concurrent.TimeUnit

class InMemoryCacheClient[F[_]: Sync: Clock](
    ref: Ref[F, Map[String, InMemoryCacheClient.Entry]]
) extends CacheClient[F] {
  import InMemoryCacheClient._

  override def get(key: String): F[Option[String]] =
    for {
      now     <- Clock[F].monotonic(TimeUnit.SECONDS)
      entries <- ref.get
    } yield entries.get(key).filter(e => now < e.expiresAt).map(_.value)

  override def set(key: String, value: String, seconds: Long = 300): F[Unit] =
    Clock[F].monotonic(TimeUnit.SECONDS).flatMap { now =>
      ref.update(_ + (key -> Entry(value, now + seconds)))
    }

  override def keys: F[Set[String]] =
    ref.get.map(_.keySet)
}

object InMemoryCacheClient {
  private[cache] case class Entry(value: String, expiresAt: Long)

  def apply[F[_]: Sync: Clock]: F[CacheClient[F]] =
    Ref.of[F, Map[String, Entry]](Map.empty).map { ref =>
      new InMemoryCacheClient[F](ref)
    }
}
