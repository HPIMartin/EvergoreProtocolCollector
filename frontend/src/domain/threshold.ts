const LEAST = 1
const MOST = 1_000_000
const PLAIN_DIGITS = /^\d+$/
const GROUPED_DIGITS = /^[1-9]\d{0,2}(?:\.\d{3})+$/

export const THRESHOLD_REFUSAL =
  'Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000.'

export interface ThresholdItem {
  readonly item: string
  readonly quality: number | null
  readonly variant: string | null
}

export interface ThresholdOffer extends ThresholdItem {
  readonly threshold: number | null
  readonly shown: boolean | null
}

export interface ThresholdEntry {
  readonly threshold: number | null
}

export function isThreshold(value: number): boolean {
  return Number.isInteger(value) && value >= LEAST && value <= MOST
}

export function thresholdEntryOf(entry: string): ThresholdEntry | null {
  if (entry === '') {
    return { threshold: null }
  }
  if (!PLAIN_DIGITS.test(entry) && !GROUPED_DIGITS.test(entry)) {
    return null
  }
  const value = Number(entry.replaceAll('.', ''))

  return isThreshold(value) ? { threshold: value } : null
}
