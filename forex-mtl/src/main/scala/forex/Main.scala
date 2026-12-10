package forex

import cats.effect._
import forex.config._
import forex.programs.rates.RefreshRatesAlgebra
import org.http4s.blaze.server.BlazeServerBuilder

object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].resource.use(_.refreshForever)

}

class Application[F[_]: Async] {

  def resource: Resource[F, RefreshRatesAlgebra[F]] =
    for {
      config <- Resource.eval(Config.load[F]("app"))
      module <- Module.make[F](config)
      _ <- BlazeServerBuilder[F]
            .bindHttp(config.http.port, config.http.host)
            .withHttpApp(module.httpApp)
            .resource
    } yield module.refreshRates

}
