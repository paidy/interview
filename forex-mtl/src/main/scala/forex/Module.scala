package forex

import cats.ApplicativeThrow
import cats.data.NonEmptyList
import cats.effect.{ Async, Resource, Temporal }
import cats.syntax.option._
import forex.config.ApplicationConfig
import forex.domain.Rate
import forex.http.rates.RatesHttpRoutes
import forex.programs.rates.{ GetRateAlgebra, GetRateProgram, RefreshRatesAlgebra, RefreshRatesProgram }
import forex.services.rates.RatesCacheAlgebra
import org.http4s._
import org.http4s.blaze.client.BlazeClientBuilder
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }
import org.typelevel.log4cats.Logger
import org.typelevel.log4cats.slf4j.Slf4jLogger

class Module[F[_]: Temporal](
    config: ApplicationConfig,
    ratesCache: RatesCacheAlgebra[F],
    refreshRates: RefreshRatesAlgebra[F]
) {

  private val ratesProgram: GetRateAlgebra[F] = GetRateProgram[F](ratesCache, config.rates.maxAge)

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

  def refreshForever: F[Nothing] = refreshRates.refreshForever

}

object Module {

  def make[F[_]: Async](config: ApplicationConfig): Resource[F, Module[F]] = {
    implicit val logger: Logger[F] = Slf4jLogger.getLoggerFromName[F]("forex.rates.refresh")

    for {
      client       <- BlazeClientBuilder[F].withRequestTimeout(config.rates.requestTimeout).withRetries(0).resource
      ratesCache   <- Resource.eval(services.rates.Interpreters.emptyInMemory[F])
      pairs        <- Resource.eval(pairsToRefresh[F])
      oneFrame     = services.oneframe.Interpreters.live(client, config.oneFrame)
      refreshRates <- Resource.eval(RefreshRatesProgram.make[F](oneFrame, ratesCache, pairs, config.rates))
      _            <- Resource.eval(refreshRates.refresh)
      cached       <- Resource.eval(ratesCache.get(pairs.head))
      _            <- Resource.eval(Logger[F].info(s"First refresh done, rates cached: ${cached.isDefined}"))
    } yield new Module[F](config, ratesCache, refreshRates)
  }

  private def pairsToRefresh[F[_]: ApplicativeThrow]: F[NonEmptyList[Rate.Pair]] =
    NonEmptyList.fromList(Rate.Pair.all).liftTo[F](new IllegalStateException("no currency pairs to refresh"))

}
