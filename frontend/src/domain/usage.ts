export interface UsageCounts {
  readonly logins: number
  readonly pageLoads: number
  readonly logouts: number
  readonly daysUsed: number
  readonly latestUse: Date | null
  readonly overview: number
  readonly stock: number
  readonly thresholds: number
  readonly bankOwn: number
  readonly bankOthers: number
  readonly storageOwn: number
  readonly storageOthers: number
  readonly explanation: number
  readonly passwordChange: number
  readonly admin: number
  readonly noView: number
  readonly beforeDeductions: number
  readonly overviewSorted: number
  readonly ledgerSorted: number
  readonly ledgerPaged: number
}

export interface AccountUsage {
  readonly name: string
  readonly counts: UsageCounts
}

export interface OpenedLedger {
  readonly ledger: 'bank' | 'storage'
  readonly avatar: string
  readonly count: number
}

export interface MemberLedgers {
  readonly member: string
  readonly ledgers: readonly OpenedLedger[]
}

export interface UsageWindow {
  readonly accounts: readonly AccountUsage[]
  readonly guild: UsageCounts
  readonly adminKey: UsageCounts
  readonly ledgersOfOthers: readonly MemberLedgers[]
}

export interface Usage {
  readonly lastThirtyDays: UsageWindow
  readonly allTheTime: UsageWindow
  readonly recordedSince: string | null
  readonly lostSinceStart: number
}
