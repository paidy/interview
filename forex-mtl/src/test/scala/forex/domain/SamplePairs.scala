package forex.domain

trait SamplePairs {

  protected val usdJpy = Rate.Pair.of(Currency.USD, Currency.JPY).get
  protected val eurGbp = Rate.Pair.of(Currency.EUR, Currency.GBP).get

}
