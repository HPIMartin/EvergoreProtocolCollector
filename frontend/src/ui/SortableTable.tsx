import { useState } from 'react'

import { formatGold, formatTimestamp, instantOf } from './format.ts'
import { inGermanOrder } from './germanOrder.ts'
import { Link } from './Link.tsx'
import { StatusPanel } from './StatusPanel.tsx'
import type { Tone } from './tone.ts'
import { toneOf } from './tone.ts'

export type SortDirection = 'ascending' | 'descending'

export type Sort = {
  readonly columnKey: string
  readonly direction: SortDirection
}

type ColumnHead = {
  readonly key: string
  readonly header: string
}

export type Column<Row> =
  | (ColumnHead & {
      readonly kind: 'text'
      readonly value: (row: Row) => string
    })
  | (ColumnHead & {
      readonly kind: 'number'
      readonly tone: Tone
      readonly value: (row: Row) => number | null
      readonly missingNote?: (row: Row) => string | null
      readonly missingTotalNote?: (total: Row) => string | null
    })
  | (ColumnHead & {
      readonly kind: 'timestamp'
      readonly value: (row: Row) => string | null
      readonly href?: (row: Row) => string
    })
  | (ColumnHead & {
      readonly kind: 'link'
      readonly value: (row: Row) => string
      readonly href: (row: Row) => string
    })

export type DeliveredOrder = {
  readonly sort: Sort | null
  readonly choose: (sort: Sort) => void
}

export type Total<Row> = {
  readonly label: string
  readonly row: Row
  readonly mark?: string
}

export type SortableTableProps<Row> = {
  readonly caption: string
  readonly columns: readonly Column<Row>[]
  readonly rows: readonly Row[]
  readonly rowKey: (row: Row) => string
  readonly emptyMessage: string
  readonly total?: Total<Row>
  readonly initialSort?: Sort
  readonly deliveredOrder?: DeliveredOrder
  readonly onSort?: (sort: Sort) => void
  readonly onFollow?: (href: string) => void
  readonly mark?: (row: Row) => string | null
}

const missingValue = '–'

const shownMissingNote = <Row,>(
  column: Column<Row>,
  row: Row,
): string | null => {
  if (column.kind !== 'number' || column.missingNote === undefined) {
    return null
  }
  return column.value(row) === null ? column.missingNote(row) : null
}

const notedAsTotal = <Row,>(column: Column<Row>): Column<Row> =>
  column.kind === 'number' && column.missingTotalNote !== undefined
    ? { ...column, missingNote: column.missingTotalNote }
    : column

const shownMark = (text: string | null | undefined): string | null =>
  text === null || text === undefined || text.trim() === '' ? null : text

type SortKey = string | number | null

const sortKeyOf = <Row,>(column: Column<Row>, row: Row): SortKey => {
  switch (column.kind) {
    case 'text':
      return column.value(row)
    case 'number':
      return column.value(row)
    case 'timestamp': {
      const timestamp = column.value(row)
      return timestamp === null ? null : instantOf(timestamp)
    }
    case 'link':
      return column.value(row)
  }
}

const compareKeys = (left: SortKey, right: SortKey): number => {
  if (typeof left === 'string' && typeof right === 'string') {
    return inGermanOrder(left, right)
  }
  if (typeof left === 'number' && typeof right === 'number') {
    return left - right
  }
  return 0
}

const sortedBy = <Row,>(
  rows: readonly Row[],
  column: Column<Row>,
  direction: SortDirection,
): readonly Row[] =>
  [...rows].sort((leftRow, rightRow) => {
    const left = sortKeyOf(column, leftRow)
    const right = sortKeyOf(column, rightRow)
    if (left === null) {
      return right === null ? 0 : 1
    }
    if (right === null) {
      return -1
    }
    return direction === 'ascending'
      ? compareKeys(left, right)
      : compareKeys(right, left)
  })

type Cell = {
  readonly text: string
  readonly tone: Tone
  readonly href: string | null
}

const cellOf = <Row,>(column: Column<Row>, row: Row): Cell => {
  switch (column.kind) {
    case 'text':
      return { text: column.value(row), tone: 'neutral', href: null }
    case 'number': {
      const value = column.value(row)
      if (value === null) {
        return { text: missingValue, tone: 'neutral', href: null }
      }
      return {
        text: formatGold(value),
        tone: toneOf(value, column.tone),
        href: null,
      }
    }
    case 'timestamp': {
      const timestamp = column.value(row)
      if (timestamp === null) {
        return { text: missingValue, tone: 'neutral', href: null }
      }
      return {
        text: formatTimestamp(timestamp),
        tone: 'neutral',
        href: column.href?.(row) ?? null,
      }
    }
    case 'link':
      return {
        text: column.value(row),
        tone: 'neutral',
        href: column.href(row),
      }
  }
}

const totalCellOf = <Row,>(column: Column<Row>, total: Total<Row>): Cell =>
  column.kind === 'number'
    ? cellOf(column, total.row)
    : { text: missingValue, tone: 'neutral', href: null }

const columnOf = <Row,>(
  columns: readonly Column<Row>[],
  columnKey: string,
): Column<Row> => {
  const column = columns.find((candidate) => candidate.key === columnKey)
  if (!column) {
    throw new TypeError(`Unknown sort column: ${columnKey}`)
  }
  return column
}

const nextSort = (current: Sort | null, columnKey: string): Sort => {
  if (current?.columnKey !== columnKey) {
    return { columnKey, direction: 'ascending' }
  }
  return {
    columnKey,
    direction: current.direction === 'ascending' ? 'descending' : 'ascending',
  }
}

const indicatorOf = (sort: Sort | null, columnKey: string): string => {
  if (sort?.columnKey !== columnKey) {
    return ''
  }
  return sort.direction === 'ascending' ? '▲' : '▼'
}

function TotalCell<Row>({ column, total }: TotalCellProps<Row>) {
  const cell = totalCellOf(column, total)
  const missingNote = shownMissingNote(notedAsTotal(column), total.row)

  return (
    <td
      className="data-table__cell"
      data-kind={column.kind}
      data-testid={`total-${column.key}`}
      data-tone={cell.tone}
    >
      {missingNote === null ? null : (
        <Mark text={missingNote} testId="total-cell-mark" />
      )}
      {cell.text}
    </td>
  )
}

type TotalCellProps<Row> = {
  readonly column: Column<Row>
  readonly total: Total<Row>
}

function Mark({ text, testId }: MarkProps) {
  return (
    <span
      className="data-table__mark"
      data-testid={testId}
      tabIndex={0}
      role="note"
    >
      <span className="data-table__mark-sign" aria-hidden="true">
        !
      </span>
      <span className="data-table__mark-hint">{text}</span>
    </span>
  )
}

type MarkProps = {
  readonly text: string
  readonly testId: string
}

export function SortableTable<Row>({
  caption,
  columns,
  rows,
  rowKey,
  emptyMessage,
  total,
  initialSort,
  deliveredOrder,
  onSort,
  onFollow,
  mark,
}: SortableTableProps<Row>) {
  const [ownSort, setOwnSort] = useState<Sort | null>(initialSort ?? null)
  const sort = deliveredOrder === undefined ? ownSort : deliveredOrder.sort

  const visibleRows =
    deliveredOrder === undefined && sort
      ? sortedBy(rows, columnOf(columns, sort.columnKey), sort.direction)
      : rows
  const totalMark = total === undefined ? null : shownMark(total.mark)

  return (
    <table className="data-table">
      <caption className="data-table__caption">{caption}</caption>
      <thead>
        <tr>
          {columns.map((column) => (
            <th
              key={column.key}
              scope="col"
              className="data-table__header"
              data-kind={column.kind}
              aria-sort={
                sort?.columnKey === column.key ? sort.direction : 'none'
              }
            >
              <button
                type="button"
                className="data-table__sort"
                onClick={() => {
                  if (deliveredOrder === undefined) {
                    const chosen = nextSort(sort, column.key)
                    setOwnSort(chosen)
                    onSort?.(chosen)
                  } else {
                    deliveredOrder.choose(nextSort(sort, column.key))
                  }
                }}
              >
                <span data-testid="column-label">{column.header}</span>
                <span className="data-table__indicator" aria-hidden="true">
                  {indicatorOf(sort, column.key)}
                </span>
              </button>
            </th>
          ))}
        </tr>
      </thead>
      <tbody>
        {visibleRows.length === 0 ? (
          <tr>
            <td className="data-table__empty" colSpan={columns.length}>
              <StatusPanel variant="empty" message={emptyMessage} />
            </td>
          </tr>
        ) : (
          visibleRows.map((row) => {
            const rowMark = shownMark(mark?.(row))
            return (
              <tr
                className="data-table__row"
                key={rowKey(row)}
                data-testid="data-row"
                data-stale={rowMark === null ? undefined : 'true'}
              >
                {columns.map((column, index) => {
                  const cell = cellOf(column, row)
                  const missingNote = shownMissingNote(column, row)
                  return (
                    <td
                      key={column.key}
                      className="data-table__cell"
                      data-kind={column.kind}
                      data-tone={cell.tone}
                      data-testid={`cell-${column.key}`}
                    >
                      {index === 0 && rowMark !== null ? (
                        <Mark text={rowMark} testId="row-mark" />
                      ) : null}
                      {missingNote === null ? null : (
                        <Mark text={missingNote} testId="cell-mark" />
                      )}
                      {cell.href === null ? (
                        cell.text
                      ) : (
                        <Link href={cell.href} onFollow={onFollow}>
                          {cell.text}
                        </Link>
                      )}
                    </td>
                  )
                })}
              </tr>
            )
          })
        )}
      </tbody>
      {total === undefined || visibleRows.length === 0 ? null : (
        <tfoot>
          <tr
            className="data-table__total"
            data-testid="total-row"
            data-stale={totalMark === null ? undefined : 'true'}
          >
            {columns.map((column, index) =>
              index === 0 ? (
                <th
                  key={column.key}
                  scope="row"
                  className="data-table__cell"
                  data-kind={column.kind}
                  data-testid={`total-${column.key}`}
                >
                  {totalMark === null ? null : (
                    <Mark text={totalMark} testId="total-mark" />
                  )}
                  {total.label}
                </th>
              ) : (
                <TotalCell column={column} key={column.key} total={total} />
              ),
            )}
          </tr>
        </tfoot>
      )}
    </table>
  )
}
