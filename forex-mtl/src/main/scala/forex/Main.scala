package forex

import scala.concurrent.ExecutionContext
import cats.effect._
import forex.config._
import fs2.Stream
import org.http4s.blaze.server.BlazeServerBuilder
import org.http4s.blaze.client.BlazeClientBuilder

/**
 * The main entry point of the application.
 *
 * This object extends `IOApp`, which is the standard way to run a Cats Effect
 * application. It sets up the application's execution context and wires
 * together the core components.
 */
object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].stream(executionContext).compile.drain.as(ExitCode.Success)

}

/**
 * The core application stream.
 *
 * This class encapsulates the application's startup logic. It builds a stream
 * that initializes the configuration, an http4s client, the main `Module`,
 * and the HTTP server.
 */
class Application[F[_]: ConcurrentEffect: Timer] {

  def stream(ec: ExecutionContext): Stream[F, Unit] =
    for {
      config <- Config.stream("app")
      client <- BlazeClientBuilder[F](ec).stream
      module = new Module[F](config, client)
      _ <- BlazeServerBuilder[F](ec)
            .bindHttp(config.http.port, config.http.host)
            .withHttpApp(module.httpApp)
            .serve
    } yield ()

}
