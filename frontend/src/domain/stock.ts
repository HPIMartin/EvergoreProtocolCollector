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

export interface RestockWarning {
  readonly item: string
  readonly quality: number | null
  readonly variant: string | null
  readonly quantity: number
  readonly threshold: number
}

export interface StockPage {
  readonly stock: Stock | null
  readonly lastFailure: Date | null
  readonly warnings: readonly RestockWarning[]
}

export function failureToName(page: StockPage): Date | null {
  const { stock, lastFailure } = page
  if (lastFailure === null) {
    return null
  }

  return stock === null || lastFailure > stock.readAt ? lastFailure : null
}
