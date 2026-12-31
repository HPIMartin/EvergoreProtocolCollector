import type { CourseReading } from '../../domain'

export type OverviewRow = {
  readonly avatar: string
  readonly bankDeposited: number
  readonly bankWithdrawn: number
  readonly stored: number
  readonly retrieved: number
  readonly guildValue: number | null
  readonly huntDays: number | null
  readonly lastStorageActivity: string | null
  readonly lastBankActivity: string | null
  readonly staleSumsFrom: string | null
}

export type LedgerRow = {
  readonly id: string
  readonly occurredAt: string
  readonly item: string
  readonly amount: number
  readonly stored: number | null
  readonly retrieved: number | null
}

export const overviewRows: readonly OverviewRow[] = [
  {
    avatar: 'Alessia',
    bankDeposited: 57938,
    bankWithdrawn: 0,
    stored: 45120,
    retrieved: 200608,
    guildValue: -97550,
    huntDays: null,
    lastStorageActivity: '2022-07-10T12:23:00Z',
    lastBankActivity: '2022-07-09T18:05:00Z',
    staleSumsFrom: '2022-07-09T03:12:00Z',
  },
  {
    avatar: 'Bambor',
    bankDeposited: 58410,
    bankWithdrawn: 0,
    stored: 169254,
    retrieved: 226494,
    guildValue: 1170,
    huntDays: 41,
    lastStorageActivity: '2022-07-10T07:41:00Z',
    lastBankActivity: '2022-07-08T20:15:00Z',
    staleSumsFrom: null,
  },
  {
    avatar: 'Evildead',
    bankDeposited: 45217,
    bankWithdrawn: 0,
    stored: 292118,
    retrieved: 239370,
    guildValue: 97965,
    huntDays: 87,
    lastStorageActivity: '2022-07-09T20:07:00Z',
    lastBankActivity: '2022-07-05T11:32:00Z',
    staleSumsFrom: null,
  },
  {
    avatar: 'Fugger',
    bankDeposited: 0,
    bankWithdrawn: 247053,
    stored: 1171710,
    retrieved: 1978211,
    guildValue: -1053554,
    huntDays: 12,
    lastStorageActivity: '2022-07-10T05:12:00Z',
    lastBankActivity: '2022-07-10T04:58:00Z',
    staleSumsFrom: null,
  },
  {
    avatar: 'Aargh',
    bankDeposited: 0,
    bankWithdrawn: 0,
    stored: 44208,
    retrieved: 44208,
    guildValue: null,
    huntDays: 0,
    lastStorageActivity: '2022-06-28T16:44:00Z',
    lastBankActivity: null,
    staleSumsFrom: null,
  },
]

export const overviewTotal: OverviewRow = {
  avatar: 'Gilde',
  bankDeposited: 161565,
  bankWithdrawn: 247053,
  stored: 1722410,
  retrieved: 2688891,
  guildValue: -1051969,
  huntDays: null,
  lastStorageActivity: null,
  lastBankActivity: null,
  staleSumsFrom: null,
}

export const ledgerRows: readonly LedgerRow[] = [
  {
    id: 'ledger-1',
    occurredAt: '2022-07-10T12:23:00Z',
    item: 'Heiltrank',
    amount: 12,
    stored: 5040,
    retrieved: null,
  },
  {
    id: 'ledger-2',
    occurredAt: '2022-07-10T07:41:00Z',
    item: 'Eisenerz',
    amount: 250,
    stored: null,
    retrieved: 12500,
  },
  {
    id: 'ledger-3',
    occurredAt: '2022-07-09T20:07:00Z',
    item: 'Wolfspelz',
    amount: 8,
    stored: 3200,
    retrieved: null,
  },
  {
    id: 'ledger-4',
    occurredAt: '2022-07-09T19:44:00Z',
    item: 'Mondkraut',
    amount: 4,
    stored: null,
    retrieved: 880,
  },
  {
    id: 'ledger-5',
    occurredAt: '2022-07-08T17:12:00Z',
    item: 'Eisenerz',
    amount: 195,
    stored: 9750,
    retrieved: null,
  },
]

const reading = (
  readAt: string,
  stadtlager: number,
  gildenlager: number,
): CourseReading => ({ readAt: new Date(readAt), stadtlager, gildenlager })

export const courseOfAMonth: readonly CourseReading[] = [
  reading('2026-01-31T04:00:00Z', 1500, 600),
  reading('2026-01-25T04:00:00Z', 2200, 600),
  reading('2026-01-20T04:00:00Z', 1800, 1500),
  reading('2026-01-14T04:00:00Z', 2600, 1500),
  reading('2026-01-10T04:00:00Z', 2500, 900),
  reading('2026-01-07T04:00:00Z', 3900, 900),
  reading('2026-01-03T04:00:00Z', 3600, 1200),
  reading('2026-01-01T04:00:00Z', 4000, 1200),
]

export const courseWithAWideGap: readonly CourseReading[] = [
  reading('2026-01-25T04:00:00Z', 100, 90),
  reading('2026-01-24T04:00:00Z', 120, 90),
  reading('2026-01-03T04:00:00Z', 700, 320),
  reading('2026-01-02T04:00:00Z', 760, 300),
  reading('2026-01-01T04:00:00Z', 800, 300),
]

const NIGHTS = 31
const DAY_IN_MILLISECONDS = 24 * 60 * 60 * 1000
const FIRST_NIGHT = Date.parse('2026-01-01T04:00:00Z')

export const courseOfEveryNightOfAMonth: readonly CourseReading[] = Array.from(
  { length: NIGHTS },
  (_, night) => {
    const stadtlager = 1800 - 40 * night + (night % 5) * 60
    const gildenlager =
      night % 7 === 3 ? stadtlager : 900 + ((night * 53) % 500)

    return reading(
      new Date(FIRST_NIGHT + night * DAY_IN_MILLISECONDS).toISOString(),
      stadtlager,
      gildenlager,
    )
  },
).reverse()

export const courseOfZerosOnly: readonly CourseReading[] = [
  reading('2026-01-31T04:00:00Z', 0, 0),
  reading('2026-01-30T04:00:00Z', 0, 0),
]
