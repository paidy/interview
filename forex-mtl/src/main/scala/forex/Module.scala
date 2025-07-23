package forex

import cats.effect.{Concurrent, Timer}
import forex.config.ApplicationConfig
import forex.http.rates.RatesHttpRoutes
import forex.services._
import forex.programs._
import cats.syntax.functor._
import org.http4s.HttpApp
import org.http4s.HttpRoutes
import org.http4s.server.middleware.{AutoSlash, Timeout}
import org.http4s.client.Client

/**
  * The Module class wires together all the core components of the Forex application:
  * - Services (live and cached)
  * - Programs (business logic)
  * - HTTP routes
  * - Middleware
  *
  * @param config The application configuration
  * @param client The http4s client for making external API calls
  */
class Module[F[_]: Concurrent: Timer](config: ApplicationConfig, client: Client[F]) {

  // Service layer: fetches and caches rates from One-Frame
  private val liveRatesService: RatesService[F] =
    RatesServices.live[F](client, config.oneFrame)

  private val cachedRatesService: RatesService[F] =
    RatesServices.cachedBatch[F](liveRatesService, config.oneFrame)

  // Program layer: business logic for rates
  private val ratesProgram: RatesProgram[F] = new forex.programs.rates.Algebra[F] {
    override def get(request: forex.programs.rates.Protocol.GetRatesRequest) =
      cachedRatesService.get(forex.domain.Rate.Pair(request.from, request.to))
        .map(_.left.map(e => forex.programs.rates.errors.Error.RateLookupFailed(e.toString)))
  }

  // HTTP routes
  private val ratesHttpRoutes: HttpRoutes[F] =
    new RatesHttpRoutes[F](ratesProgram).routes

  // Middleware types
  type PartialMiddleware = HttpRoutes[F] => HttpRoutes[F]
  type TotalMiddleware   = HttpApp[F] => HttpApp[F]

  // HTTP middleware
  private val routesMiddleware: PartialMiddleware = AutoSlash(_)
  private val appMiddleware: TotalMiddleware = Timeout(config.http.timeout)

  // Compose the final HTTP app
  val httpApp: HttpApp[F] =
    appMiddleware(routesMiddleware(ratesHttpRoutes).orNotFound)
}
