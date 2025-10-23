
package forex


import cats.effect.implicits._
import scala.concurrent.ExecutionContext
import cats.effect._
import forex.config._
import forex.services.rates.interpreters.RatesCacheJob
import fs2.Stream
import org.http4s.blaze.server.BlazeServerBuilder
import org.http4s.blaze.client.BlazeClientBuilder
import redis.clients.jedis.JedisPool


object Main extends IOApp {

  override def run(args: List[String]): IO[ExitCode] =
    new Application[IO].stream(executionContext).compile.drain.as(ExitCode.Success)

}


class Application[F[_]: ConcurrentEffect: Timer] {


  def stream(ec: ExecutionContext): Stream[F, Unit] =
    for {
      config <- Config.stream("app")
      client <- Stream.resource(BlazeClientBuilder[F](ec).resource)
      redisCmds <-
        Stream.resource(Resource.make(Sync[F].delay(new JedisPool(config.redis.host, config.redis.port)))(pool =>
          Sync[F].delay(pool.close())
        ))
      oneFrameClient = new forex.services.rates.interpreters.OneFrameLive[F](config.oneframe.baseUrl, config.oneframe.token, client, 3)
      ttl = config.redis.ttlMinutes * 60L
      ratesService = new forex.services.rates.interpreters.RedisCached[F](oneFrameClient, redisCmds, ttl)
      job = new RatesCacheJob[F](oneFrameClient, ratesService)
      module = new Module[F](config, Some(ratesService))
      _ <- Stream.eval(job.start.start)
      _ <- BlazeServerBuilder[F](ec)
        .bindHttp(config.http.port, config.http.host)
        .withHttpApp(module.httpApp)
        .serve
    } yield ()
}