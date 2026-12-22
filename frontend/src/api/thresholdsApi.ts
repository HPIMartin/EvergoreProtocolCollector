import type { ThresholdItem, ThresholdOffer } from '../domain'

export interface ThresholdsApi {
  thresholds: () => Promise<readonly ThresholdOffer[]>
  setThreshold: (item: ThresholdItem, threshold: number | null) => Promise<void>
  setShown: (item: ThresholdItem, shown: boolean) => Promise<void>
}
