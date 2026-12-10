package forex.programs.rates

trait RefreshRatesAlgebra[F[_]] {
  def refresh: F[Unit]
  def refreshForever: F[Nothing]
}
