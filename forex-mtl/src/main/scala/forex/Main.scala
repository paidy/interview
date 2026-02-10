package forex

import scala.concurrent.ExecutionContext
import cats.effect.{ ConcurrentEffect, ExitCode, IO, IOApp, Timer }
import forex.config._
import fs2.Stream
import org.http4s.blaze.server.BlazeServerBuilder

object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].stream(executionContext).compile.drain.as(ExitCode.Success)

}

class Application[F[_]: ConcurrentEffect: Timer] {

  def stream(ec: ExecutionContext): Stream[F, Unit] =
    for {
      config <- Config.stream("app")
      module = new Module[F](config)
      httpApp <- Stream.resource(module.createApp())
      _ <- BlazeServerBuilder[F](ec)
            .bindHttp(config.http.port, config.http.host)
            .withHttpApp(httpApp)
            .serve
    } yield ()

}
