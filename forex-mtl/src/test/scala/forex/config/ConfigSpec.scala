package forex.config

import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ConfigSpec extends AnyFunSuite with Matchers {

  test("application.conf loads") {
    Config.stream[IO]("app").compile.lastOrError.attempt.unsafeRunSync().isRight shouldBe true
  }

}
