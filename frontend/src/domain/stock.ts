export interface StockHolding {
  readonly item: string
  readonly quality: number | null
  readonly variant: string | null
  readonly quantity: number
}

export interface Stock {
  readonly readAt: Date
  readonly gildenkasse: number
  readonly stadtlager: readonly StockHolding[]
  readonly gildenlager: readonly StockHolding[]
}

export interface StockPage {
  readonly stock: Stock | null
  readonly lastFailure: Date | null
}
