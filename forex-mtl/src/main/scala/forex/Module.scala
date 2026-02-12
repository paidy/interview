package forex

import cats.effect.{ Concurrent, Timer }
import cats.syntax.functor._
import forex.config.ApplicationConfig
import forex.http.rates.RatesHttpRoutes
import forex.programs._
import forex.services._
import forex.services.cache.RatesCache
import org.http4s._
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }

class Module[F[_]: Concurrent: Timer] private (
    config: ApplicationConfig,
    ratesProgram: RatesProgram[F]
) {

  private val ratesHttpRoutes: HttpRoutes[F] = new RatesHttpRoutes[F](ratesProgram).routes

  type PartialMiddleware = HttpRoutes[F] => HttpRoutes[F]
  type TotalMiddleware   = HttpApp[F] => HttpApp[F]

  private val routesMiddleware: PartialMiddleware = {
    { http: HttpRoutes[F] =>
      AutoSlash(http)
    }
  }

  private val appMiddleware: TotalMiddleware = { http: HttpApp[F] =>
    Timeout(config.http.timeout)(http)
  }

  private val http: HttpRoutes[F] = ratesHttpRoutes

  val httpApp: HttpApp[F] = appMiddleware(routesMiddleware(http).orNotFound)

}

object Module {
  def apply[F[_]: Concurrent: Timer](
      config: ApplicationConfig,
      ratesService: RatesService[F],
      ratesCache: RatesCache[F]
  ): F[Module[F]] =
    for {
      ratesProgram <- RatesProgram[F](ratesService, ratesCache)
    } yield new Module[F](config, ratesProgram)
}
