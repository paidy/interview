package forex

import cats.effect.{ ConcurrentEffect, Timer }
import forex.config.ApplicationConfig
import forex.http.rates.RatesHttpRoutes
import forex.programs._
import forex.services._
import forex.services.rates.cache.InMemoryRateCache
import forex.services.rates.interpreters.OneFrameLive
import org.http4s._
import org.http4s.client.Client
import org.http4s.server.middleware.{ AutoSlash, Timeout }
import forex.services.rates.RatesServices

class Module[F[_]: ConcurrentEffect: Timer](
                                             config: ApplicationConfig,
                                             client: Client[F]               // ✅ inject client
                                           ) {

  private val cache =
    new InMemoryRateCache[F](config.oneFrame.ttl)

  private val oneFrame =
    new OneFrameLive[F](
      client,
      Uri.unsafeFromString(config.oneFrame.baseUrl),
      config.oneFrame.token
    )

  private val ratesService: RatesService[F] =
    RatesServices.live[F](oneFrame, cache)

  private val ratesProgram: RatesProgram[F] =
    RatesProgram[F](ratesService)

  private val routes: HttpRoutes[F] =
    new RatesHttpRoutes[F](ratesProgram).routes

  val httpApp: HttpApp[F] =
    Timeout(config.http.timeout)(
      AutoSlash(routes).orNotFound
    )
}
