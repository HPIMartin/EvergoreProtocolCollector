import { useState } from 'react'

import { CourseChart } from '../CourseChart.tsx'
import { OptionSwitch } from '../OptionSwitch.tsx'
import type { NavigationLink } from '../PageFrame.tsx'
import { PageFrame } from '../PageFrame.tsx'
import { Pagination } from '../Pagination.tsx'
import {
  GUILD_STALE_SUMS_NOTE,
  GUILD_UNCOUNTED_HUNT_DAYS_NOTE,
  UNCOUNTED_HUNT_DAYS_NOTE,
  staleSumsNoteOf,
} from '../../domain'
import { formatTimestamp } from '../format.ts'
import type { Column } from '../SortableTable.tsx'
import { SortableTable } from '../SortableTable.tsx'
import type { Stat } from '../StatHeader.tsx'
import { StatHeader } from '../StatHeader.tsx'
import { StatusPanel } from '../StatusPanel.tsx'
import type { LedgerRow, OverviewRow } from './fixtures.ts'
import {
  courseOfAMonth,
  courseOfEveryNightOfAMonth,
  courseOfZerosOnly,
  courseWithAWideGap,
  ledgerRows,
  overviewRows,
  overviewTotal,
} from './fixtures.ts'

const guildPosition: readonly Stat[] = [
  {
    key: 'bank',
    label: 'Gildenbank',
    value: 119334247,
    positiveTone: 'credit',
    absentNote: 'noch nicht berechnet',
  },
  {
    key: 'storage',
    label: 'Gildenlagerwert',
    value: 20231794,
    positiveTone: 'credit',
    absentNote: 'noch nicht berechnet',
  },
  {
    key: 'donation',
    label: 'Gildenspende',
    value: 104597124,
    positiveTone: 'credit',
    absentNote: 'noch nicht berechnet',
  },
  {
    key: 'subsidy',
    label: 'Handwerkssubventionen',
    value: 39441922,
    positiveTone: 'neutral',
    absentNote: 'noch nicht berechnet',
  },
  {
    key: 'unknown',
    label: 'Noch offen',
    value: null,
    positiveTone: 'neutral',
    absentNote: 'noch nicht berechnet',
  },
]

const navigation: readonly NavigationLink[] = [
  { label: 'Übersicht', href: '/overview', current: true },
  { label: 'Bank', href: '/avatars/Bambor/bank', current: false },
  { label: 'Lager', href: '/avatars/Bambor/storage', current: false },
]

const overviewColumns: readonly Column<OverviewRow>[] = [
  { key: 'avatar', header: 'Avatar', kind: 'text', value: (row) => row.avatar },
  {
    key: 'bankDeposited',
    header: 'Bank-Einzahlung',
    kind: 'number',
    tone: 'credit',
    value: (row) => row.bankDeposited,
  },
  {
    key: 'bankWithdrawn',
    header: 'Bank-Auszahlung',
    kind: 'number',
    tone: 'debit',
    value: (row) => row.bankWithdrawn,
  },
  {
    key: 'stored',
    header: 'Einlagerung',
    kind: 'number',
    tone: 'credit',
    value: (row) => row.stored,
  },
  {
    key: 'retrieved',
    header: 'Entnahme',
    kind: 'number',
    tone: 'debit',
    value: (row) => row.retrieved,
  },
  {
    key: 'guildValue',
    header: 'Nach Abzügen',
    kind: 'number',
    tone: 'neutral',
    value: (row) => row.guildValue,
    missingNote: () => 'Kein Wert: für diese Zeile noch nicht berechnet.',
  },
  {
    key: 'huntDays',
    header: 'Jagdtage',
    kind: 'number',
    tone: 'neutral',
    value: (row) => row.huntDays,
    missingNote: () => UNCOUNTED_HUNT_DAYS_NOTE,
    missingTotalNote: () => GUILD_UNCOUNTED_HUNT_DAYS_NOTE,
  },
  {
    key: 'lastStorageActivity',
    header: 'Letzte Lageraktivität',
    kind: 'timestamp',
    value: (row) => row.lastStorageActivity,
  },
  {
    key: 'lastBankActivity',
    header: 'Letzte Bankaktivität',
    kind: 'timestamp',
    value: (row) => row.lastBankActivity,
  },
]

const ledgerColumns: readonly Column<LedgerRow>[] = [
  {
    key: 'occurredAt',
    header: 'Zeitpunkt',
    kind: 'timestamp',
    value: (row) => row.occurredAt,
  },
  { key: 'item', header: 'Gegenstand', kind: 'text', value: (row) => row.item },
  {
    key: 'amount',
    header: 'Anzahl',
    kind: 'number',
    tone: 'neutral',
    value: (row) => row.amount,
  },
  {
    key: 'stored',
    header: 'Einlagerung',
    kind: 'number',
    tone: 'credit',
    value: (row) => row.stored,
  },
  {
    key: 'retrieved',
    header: 'Entnahme',
    kind: 'number',
    tone: 'debit',
    value: (row) => row.retrieved,
  },
]

function markOfStaleSums(row: OverviewRow): string | null {
  return row.staleSumsFrom === null
    ? null
    : staleSumsNoteOf(formatTimestamp(row.staleSumsFrom))
}

function FigureSwitch() {
  const [figure, setFigure] = useState<'contribution' | 'balance'>(
    'contribution',
  )

  return (
    <OptionSwitch
      legend="Letzte Spalte"
      name="gallery-figure"
      onSelect={setFigure}
      options={[
        { value: 'contribution', label: 'Nach Abzügen' },
        { value: 'balance', label: 'Vor Abzügen' },
      ]}
      selected={figure}
    />
  )
}

export function UiGallery() {
  return (
    <PageFrame brand="Evergore Gildenbank" navigation={navigation}>
      <h1>Bausteine der Oberfläche</h1>
      <section className="page-section" data-testid="gallery-position">
        <h2>Lage der Gilde</h2>
        <StatHeader stats={guildPosition} />
        <FigureSwitch />
      </section>
      <section className="page-section" data-testid="gallery-overview">
        <h2>Übersicht</h2>
        <SortableTable
          caption="Beiträge der Gildenmitglieder"
          columns={overviewColumns}
          rows={overviewRows}
          rowKey={(row) => row.avatar}
          emptyMessage="Es ist noch kein Mitglied erfasst."
          total={{
            label: 'Gilde',
            row: overviewTotal,
            mark: GUILD_STALE_SUMS_NOTE,
          }}
          mark={markOfStaleSums}
          initialSort={{ columnKey: 'avatar', direction: 'ascending' }}
        />
      </section>
      <section className="page-section" data-testid="gallery-ledger">
        <h2>Lagerbuch</h2>
        <SortableTable
          caption="Bambors Lagerbewegungen, neueste zuerst"
          columns={ledgerColumns}
          rows={ledgerRows}
          rowKey={(row) => row.id}
          emptyMessage="Für diesen Avatar ist nichts verzeichnet."
        />
      </section>
      <section className="page-section" data-testid="gallery-course-chart">
        <h2>Verlauf eines Bestands</h2>
        <h3>Zwirn, ein Monat</h3>
        <CourseChart readings={courseOfAMonth} />
        <h3>Zwirn, mit einer langen Lücke zwischen zwei Lesungen</h3>
        <CourseChart readings={courseWithAWideGap} />
        <h3>Zwirn, jede Nacht eines Monats</h3>
        <CourseChart readings={courseOfEveryNightOfAMonth} />
        <h3>Zwirn, nur Nullen</h3>
        <CourseChart readings={courseOfZerosOnly} />
      </section>
      <section className="page-section" data-testid="gallery-states">
        <h2>Zustände</h2>
        <StatusPanel variant="loading" message="Die Gildenbank wird gelesen." />
        <StatusPanel
          variant="empty"
          message="Für diesen Avatar ist nichts verzeichnet."
        />
        <StatusPanel
          variant="error"
          message="Die Gildenbank ist gerade nicht erreichbar."
        />
      </section>
      <section className="page-section" data-testid="gallery-empty">
        <h2>Tabelle ohne Zeilen</h2>
        <SortableTable<LedgerRow>
          caption="Bankbewegungen"
          columns={ledgerColumns}
          rows={[]}
          rowKey={(row) => row.id}
          emptyMessage="Für diesen Zeitraum sind keine Bewegungen verzeichnet."
        />
      </section>
      <section className="page-section" data-testid="gallery-pagination">
        <h2>Seitennavigation</h2>
        <Pagination
          previousHref="/avatars/Bambor/bank"
          nextHref="/avatars/Bambor/bank?page=2"
        />
      </section>
    </PageFrame>
  )
}
