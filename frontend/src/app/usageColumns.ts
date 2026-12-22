import type { UsageCounts } from '../domain'
import { inGermanOrder } from '../ui'

export interface UsageColumn {
  readonly header: string
  readonly count: (counts: UsageCounts) => number
}

export function neverUsedIn(guild: UsageCounts): readonly string[] {
  return VIEW_AND_OPTION_COLUMNS.filter((column) => column.count(guild) === 0)
    .map((column) => column.header)
    .sort(inGermanOrder)
}

export const VIEW_AND_OPTION_COLUMNS: readonly UsageColumn[] = [
  { header: 'Übersicht', count: (counts) => counts.overview },
  { header: 'Bestand', count: (counts) => counts.stock },
  { header: 'Schwellen', count: (counts) => counts.thresholds },
  { header: 'Bank (eigene)', count: (counts) => counts.bankOwn },
  { header: 'Bank (fremde)', count: (counts) => counts.bankOthers },
  { header: 'Lager (eigenes)', count: (counts) => counts.storageOwn },
  { header: 'Lager (fremdes)', count: (counts) => counts.storageOthers },
  { header: 'Erklärseite', count: (counts) => counts.explanation },
  { header: 'Passwort ändern', count: (counts) => counts.passwordChange },
  { header: 'Admin-Seite', count: (counts) => counts.admin },
  { header: 'Keine Ansicht', count: (counts) => counts.noView },
  { header: 'Vor Abzügen', count: (counts) => counts.beforeDeductions },
  { header: 'Übersicht sortiert', count: (counts) => counts.overviewSorted },
  { header: 'Vorgänge sortiert', count: (counts) => counts.ledgerSorted },
  { header: 'Vorgänge geblättert', count: (counts) => counts.ledgerPaged },
]
