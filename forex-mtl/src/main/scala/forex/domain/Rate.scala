package forex.domain

case class Rate(
    pair: Rate.Pair,
    price: Price,
    timestamp: Timestamp
)

object Rate {
  final case class Pair(
      from: Currency,
      to: Currency
  )

  val seedPairs: List[Pair] =
    for {
      from <- Currency.seedCurrencies
      to   <- Currency.seedCurrencies
      if from != to
    } yield Pair(from, to)
}
