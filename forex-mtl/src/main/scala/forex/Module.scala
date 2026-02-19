package forex

import cats.effect.{ ConcurrentEffect, Resource, Timer }
import forex.config.ApplicationConfig
import forex.http.rates.RatesHttpRoutes
import forex.services._
import forex.services.cache.RatesCache
import forex.services.s3.S3RatesClient
import forex.programs._
import org.http4s._
import org.http4s.implicits._
import org.http4s.server.middleware.{ AutoSlash, Timeout }

class Module[F[_]: ConcurrentEffect: Timer](config: ApplicationConfig) {

  def createApp(): Resource[F, HttpApp[F]] = {
    val s3Client = S3RatesClient.make[F](config.ratesStore)
    for {
      cacheAndJob  <- Resource.eval(RatesCache.make[F](s3Client, config.ratesStore))
      (cache, syncJob) = cacheAndJob
      _ <- Resource.make(ConcurrentEffect[F].start(syncJob))(_.cancel)
    } yield httpApp(cache)
  }

  private def httpApp(cache: RatesCache[F]): HttpApp[F] = {
    val ratesService = RatesServices.cached[F](cache)
    val ratesProgram = RatesProgram[F](ratesService)
    val routes = new RatesHttpRoutes[F](ratesProgram).routes
    Timeout(config.http.timeout)(AutoSlash(routes).orNotFound)
  }

}
