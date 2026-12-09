package forex.domain

case class Rate(
    pair: Rate.Pair,
    price: Price,
    timestamp: Timestamp
)

object Rate {
  sealed abstract case class Pair(
      from: Currency,
      to: Currency
  )

  object Pair {
    def of(from: Currency, to: Currency): Option[Pair] =
      if (from == to) None
      else Some(new Pair(from, to) {})
  }
}
