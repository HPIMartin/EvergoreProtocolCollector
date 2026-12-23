import type { StockItem, ThresholdOffer } from '../domain'

export interface ThresholdsApi {
  thresholds: () => Promise<readonly ThresholdOffer[]>
  setThreshold: (item: StockItem, threshold: number | null) => Promise<void>
  setShown: (item: StockItem, shown: boolean) => Promise<void>
}
