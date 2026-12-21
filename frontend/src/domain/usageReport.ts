type ViewWithoutAvatar =
  | 'overview'
  | 'stock'
  | 'thresholds'
  | 'explanation'
  | 'admin'
  | 'password'
  | 'none'

type ReportedLedger = 'bank' | 'storage'

type SortOrder = 'ascending' | 'descending'

export type UsageReport =
  | { readonly view: ViewWithoutAvatar }
  | { readonly view: ReportedLedger; readonly avatar: string }
  | {
      readonly option: 'lastColumn'
      readonly figure: 'balance' | 'contribution'
    }
  | {
      readonly option: 'overviewSort'
      readonly column: string
      readonly direction: SortOrder
    }
  | {
      readonly option: 'ledgerSort'
      readonly ledger: ReportedLedger
      readonly column: string
      readonly direction: SortOrder
    }
  | { readonly option: 'ledgerPage'; readonly step: 'next' | 'previous' }
