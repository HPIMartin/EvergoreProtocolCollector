import type { CollectionKind, FailedStep, ListedCollection } from '../domain'
import { formatCount, formatTimestamp } from '../ui'

const NONE_RECORDED = 'Letzte Sammlungen: noch keine Sammlung aufgezeichnet'
const MILLISECONDS_PER_MINUTE = 60_000

const KIND_WORDS: Record<CollectionKind, string> = {
  DAILY: 'täglich',
  BY_HAND: 'von Hand',
}

const FAILED_STEP_WORDS: Record<FailedStep, string> = {
  PROTOCOLS_NOT_READ: 'Protokolle nicht gelesen',
  MOVEMENTS_NOT_STORED: 'Vorgänge nicht gespeichert',
  FIGURES_NOT_RECOMPUTED: 'Zahlen nicht neu berechnet',
  STOCK_NOT_READ: 'Bestand nicht gelesen',
}

export interface CollectionListProps {
  readonly collections: readonly ListedCollection[]
}

export function CollectionList({ collections }: CollectionListProps) {
  if (collections.length === 0) {
    return <p data-testid="collections-empty">{NONE_RECORDED}</p>
  }

  return (
    <>
      <h3 data-testid="collections-title">Letzte Sammlungen</h3>
      <table className="data-table" data-testid="collections">
        <thead>
          <tr>
            <th className="data-table__cell">Beginn</th>
            <th className="data-table__cell">Art</th>
            <th className="data-table__cell">Dauer</th>
            <th className="data-table__cell">Ausgang</th>
            <th className="data-table__cell">Neu in der Bank</th>
            <th className="data-table__cell">Neu im Lager</th>
          </tr>
        </thead>
        <tbody>
          {collections.map((collection) => (
            <tr
              key={collection.startedAt.toISOString()}
              className="data-table__row"
              data-testid="collection-row"
            >
              <td className="data-table__cell">
                {formatTimestamp(collection.startedAt.toISOString())}
              </td>
              <td className="data-table__cell">
                {KIND_WORDS[collection.kind]}
              </td>
              <td className="data-table__cell">{durationOf(collection)}</td>
              <td className="data-table__cell">{outcomeOf(collection)}</td>
              <td className="data-table__cell">
                {countOf(collection.bankAdded)}
              </td>
              <td className="data-table__cell">
                {countOf(collection.storageAdded)}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}

function durationOf({ startedAt, endedAt }: ListedCollection): string {
  if (endedAt === null) {
    return ''
  }
  const minutes = Math.floor(
    (endedAt.getTime() - startedAt.getTime()) / MILLISECONDS_PER_MINUTE,
  )

  return minutes < 1 ? 'unter 1 min' : `${minutes} min`
}

function outcomeOf({ outcome, failedSteps }: ListedCollection): string {
  switch (outcome) {
    case 'SUCCEEDED':
      return failedSteps.includes('STOCK_NOT_READ')
        ? `gelungen, ${FAILED_STEP_WORDS.STOCK_NOT_READ}`
        : 'gelungen'
    case 'FAILED':
      return `gescheitert: ${failedSteps.map((step) => FAILED_STEP_WORDS[step]).join(', ')}`
    case 'RUNNING':
      return 'läuft'
    case 'CUT_OFF':
      return 'abgebrochen'
  }
}

function countOf(count: number | null): string {
  return count === null ? '' : formatCount(count)
}
