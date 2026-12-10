package forex.services.oneframe

import java.time.OffsetDateTime

import forex.domain.{ Currency, Price, Rate, Timestamp }
import forex.services.oneframe.Protocol._
import io.circe.Decoder
import io.circe.parser.decode
import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ProtocolSpec extends AnyFunSuite with Matchers {

  private val response =
    """[
      |{"from":"USD","to":"JPY","bid":0.6118225421857174,"ask":0.8243869101616611,"price":0.71810472617368925,
      |"time_stamp":"2026-12-09T17:05:24.473Z"},
      |{"from":"EUR","to":"GBP","bid":0.24983157691948898,"ask":0.35825930529235384,"price":0.30404544110592141,
      |"time_stamp":"2026-12-09T17:05:42.69Z"}
      |]""".stripMargin

  test("an example One-Frame response decodes to rates") {
    decode(response)(Decoder[List[Rate]]) shouldBe Right(
      List(
        Rate(
          Rate.Pair.of(Currency.USD, Currency.JPY).get,
          Price(BigDecimal("0.71810472617368925")),
          Timestamp(OffsetDateTime.parse("2026-12-09T17:05:24.473Z"))
        ),
        Rate(
          Rate.Pair.of(Currency.EUR, Currency.GBP).get,
          Price(BigDecimal("0.30404544110592141")),
          Timestamp(OffsetDateTime.parse("2026-12-09T17:05:42.69Z"))
        )
      )
    )
  }

}
