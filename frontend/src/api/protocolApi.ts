import type {
  Account,
  AdminStatus,
  BankEntry,
  Ledger,
  Overview,
  Role,
  StockPage,
  StorageEntry,
  Usage,
  UsageReport,
} from '../domain'

import type { LedgerSort } from './ledgerSort.ts'
import type { PageWindow } from './pageWindow.ts'

export interface ProtocolApi {
  overview: (window: PageWindow) => Promise<Overview>
  stock: () => Promise<StockPage>
  adminStatus: () => Promise<AdminStatus>
  adminAccounts: () => Promise<Account[]>
  adminUsage: () => Promise<Usage>
  resetPassword: (name: string) => Promise<string>
  setRole: (name: string, role: Role) => Promise<void>
  startCollection: () => Promise<void>
  report: (report: UsageReport) => void
  bankEntries: (
    avatar: string,
    window: PageWindow,
    sort?: LedgerSort | null,
  ) => Promise<Ledger<BankEntry>>
  storageEntries: (
    avatar: string,
    window: PageWindow,
    sort?: LedgerSort | null,
  ) => Promise<Ledger<StorageEntry>>
}
