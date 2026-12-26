export interface AdminStatus {
  readonly lastUpdated: Date | null
  readonly lastSuccessfulScrape: Date | null
  readonly lastScrapeFailure: Date | null
  readonly lastSuccessfulRecompute: Date | null
  readonly lastRecomputeFailure: Date | null
  readonly lastStockReadingFailure: Date | null
  readonly unknownItemNames: readonly string[]
  readonly failedAvatarNames: readonly string[]
  readonly roundTrips: readonly RoundTrip[]
  readonly roundTripAbstentions: readonly RoundTripAbstention[]
  readonly collectionRunningSince: Date | null
  readonly nextCollectionFrom: Date | null
  readonly collections: readonly ListedCollection[]
}

export interface RoundTrip {
  readonly avatar: string
  readonly item: string
  readonly quantity: number
}

export interface RoundTripAbstention {
  readonly avatar: string
  readonly item: string
}

const COLLECTION_KINDS = ['DAILY', 'BY_HAND'] as const
const COLLECTION_OUTCOMES = [
  'SUCCEEDED',
  'FAILED',
  'RUNNING',
  'CUT_OFF',
] as const
const FAILED_STEPS = [
  'PROTOCOLS_NOT_READ',
  'MOVEMENTS_NOT_STORED',
  'FIGURES_NOT_RECOMPUTED',
  'STOCK_NOT_READ',
] as const

export type CollectionKind = (typeof COLLECTION_KINDS)[number]
export type CollectionOutcome = (typeof COLLECTION_OUTCOMES)[number]
export type FailedStep = (typeof FAILED_STEPS)[number]

export function isCollectionKind(value: unknown): value is CollectionKind {
  return COLLECTION_KINDS.some((kind) => kind === value)
}

export function isCollectionOutcome(
  value: unknown,
): value is CollectionOutcome {
  return COLLECTION_OUTCOMES.some((outcome) => outcome === value)
}

export function isFailedStep(value: unknown): value is FailedStep {
  return FAILED_STEPS.some((step) => step === value)
}

export interface ListedCollection {
  readonly startedAt: Date
  readonly kind: CollectionKind
  readonly endedAt: Date | null
  readonly outcome: CollectionOutcome
  readonly failedSteps: readonly FailedStep[]
  readonly bankAdded: number | null
  readonly storageAdded: number | null
}
