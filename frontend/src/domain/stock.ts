export interface StockHolding {
  readonly item: string
  readonly quality: number | null
  readonly variant: string | null
  readonly quantity: number
  readonly category: string | null
  readonly shown: boolean
}

export interface StockGroup {
  readonly category: string | null
  readonly holdings: readonly StockHolding[]
}

export function stockGroupsOf(holdings: readonly StockHolding[]): StockGroup[] {
  const groups = new Map<string | null, StockHolding[]>()
  for (const holding of holdings.filter((shown) => shown.shown)) {
    const group = groups.get(holding.category) ?? []
    group.push(holding)
    groups.set(holding.category, group)
  }

  return [...groups].map(([category, grouped]) => ({
    category,
    holdings: grouped,
  }))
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
