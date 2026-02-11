package forex

import scala.concurrent.ExecutionContext
import cats.effect._
import forex.config._
import forex.services.RatesServices
import forex.services.cache.{ InMemoryCacheClient, RatesCache }
import fs2.Stream
import org.http4s.blaze.client.BlazeClientBuilder
import org.http4s.blaze.server.BlazeServerBuilder

object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].stream(executionContext).compile.drain.as(ExitCode.Success)

}

class Application[F[_]: ConcurrentEffect: Timer] {

  def stream(ec: ExecutionContext): Stream[F, Unit] =
    for {
      config       <- Config.stream("app")
      client       <- BlazeClientBuilder[F](ec).stream
      cacheClient  <- Stream.eval(InMemoryCacheClient[F])
      ratesCache    = RatesCache[F](cacheClient)
      ratesService  = RatesServices.live[F](client, config.oneFrame)
      module       <- Stream.eval(Module[F](config, ratesService, ratesCache))
      _ <- BlazeServerBuilder[F](ec)
            .bindHttp(config.http.port, config.http.host)
            .withHttpApp(module.httpApp)
            .serve
    } yield ()

}
