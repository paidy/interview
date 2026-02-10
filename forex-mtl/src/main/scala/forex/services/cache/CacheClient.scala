package forex.services.cache

trait CacheClient[F[_]] {
  def get(key: String): F[Option[String]]
  def set(key: String, value: String, seconds: Long = 300): F[Unit]
  def keys: F[Set[String]]
}
