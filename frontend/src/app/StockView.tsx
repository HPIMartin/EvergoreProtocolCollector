import { Fragment } from 'react'

import type { ProtocolApi } from '../api'
import type {
  CourseStorage,
  RestockWarning,
  Stock,
  StockGroup,
  StockHolding,
} from '../domain'
import { failureToName, stockGroupsOf } from '../domain'
import { formatCount, formatGold, formatTimestamp } from '../ui'

import { LoadedView } from './LoadedView.tsx'
import { requestKeyOf } from './requestKey.ts'
import type { CourseOpening } from './StockCourse.tsx'
import {
  courseItemOf,
  CourseUnder,
  ItemName,
  useCourseOpening,
} from './StockCourse.tsx'
import { useLoad } from './useLoad.ts'

const HOLDING_COLUMNS = 4
const WARNING_COLUMNS = 5

export interface StockViewProps {
  readonly api: ProtocolApi
}

export function StockView({ api }: StockViewProps) {
  const load = useLoad(() => api.stock(), requestKeyOf('stock', null))

  return (
    <section data-testid="stock-page">
      <h2 data-testid="view-title">Bestand</h2>
      <LoadedView load={load}>
        {(page) => (
          <>
            <FailedReading failedAt={failureToName(page)} />
            {page.stock === null ? (
              <p>Der Bestand wurde noch nicht gelesen.</p>
            ) : (
              <StockReading
                api={api}
                stock={page.stock}
                warnings={page.warnings}
              />
            )}
          </>
        )}
      </LoadedView>
    </section>
  )
}

function FailedReading({ failedAt }: { readonly failedAt: Date | null }) {
  if (failedAt === null) {
    return null
  }

  return (
    <p>{`Der Bestand konnte am ${formatTimestamp(failedAt.toISOString())} nicht gelesen werden.`}</p>
  )
}

interface StockReadingProps {
  readonly api: ProtocolApi
  readonly stock: Stock
  readonly warnings: readonly RestockWarning[]
}

function StockReading({ api, stock, warnings }: StockReadingProps) {
  const courses = useCourseOpening(api)

  return (
    <>
      <p data-testid="stock-moment">{`Stand: ${formatTimestamp(stock.readAt.toISOString())}`}</p>
      <p data-testid="gildenkasse">{`Gildenkasse: ${formatGold(stock.gildenkasse)} Gold`}</p>
      <Warnings warnings={warnings} courses={courses} />
      <Storage
        testId="stadtlager"
        name="Stadtlager"
        holdings={stock.stadtlager}
        courses={courses}
      />
      <Storage
        testId="gildenlager"
        name="Gildenlager"
        holdings={stock.gildenlager}
        courses={courses}
      />
    </>
  )
}

function Warnings({
  warnings,
  courses,
}: {
  readonly warnings: readonly RestockWarning[]
  readonly courses: CourseOpening
}) {
  if (warnings.length === 0) {
    return null
  }

  return (
    <table data-testid="warnings">
      <caption>Nachkaufen</caption>
      <thead>
        <tr>
          <th>Gegenstand</th>
          <th>Qualität</th>
          <th>Variante</th>
          <th>Bestand</th>
          <th>Schwelle</th>
        </tr>
      </thead>
      <tbody>
        {warnings.map((warning, position) => (
          <Fragment key={`${String(position)}: ${warning.item}`}>
            <tr data-testid="stock-row">
              <td>
                <ItemName
                  courses={courses}
                  item={courseItemOf(warning)}
                  place="warnings"
                />
              </td>
              <td>{warning.quality === null ? '' : String(warning.quality)}</td>
              <td>{warning.variant ?? ''}</td>
              <td>{formatCount(warning.quantity)}</td>
              <td>{formatCount(warning.threshold)}</td>
            </tr>
            <CourseUnder
              columns={WARNING_COLUMNS}
              courses={courses}
              item={courseItemOf(warning)}
              place="warnings"
            />
          </Fragment>
        ))}
      </tbody>
    </table>
  )
}

interface StorageProps {
  readonly testId: CourseStorage
  readonly name: string
  readonly holdings: readonly StockHolding[]
  readonly courses: CourseOpening
}

function Storage({ testId, name, holdings, courses }: StorageProps) {
  if (holdings.length === 0) {
    return <p>{`${name}: keine Gegenstände`}</p>
  }
  const groups = stockGroupsOf(holdings)
  if (groups.length === 0) {
    return <p>{`${name}: alle Gegenstände ausgeblendet`}</p>
  }

  return (
    <table data-testid={testId}>
      <caption>{name}</caption>
      <thead>
        <tr>
          <th>Gegenstand</th>
          <th>Qualität</th>
          <th>Variante</th>
          <th>Menge</th>
        </tr>
      </thead>
      {groups.map((group) => (
        <CategoryGroup
          key={group.category ?? ''}
          group={group}
          place={testId}
          courses={courses}
        />
      ))}
    </table>
  )
}

interface CategoryGroupProps {
  readonly group: StockGroup
  readonly place: CourseStorage
  readonly courses: CourseOpening
}

function CategoryGroup({ group, place, courses }: CategoryGroupProps) {
  return (
    <tbody>
      {group.category === null ? null : (
        <tr data-testid="stock-category">
          <th scope="rowgroup" colSpan={HOLDING_COLUMNS}>
            {group.category}
          </th>
        </tr>
      )}
      {group.holdings.map((holding, position) => (
        <Fragment key={`${String(position)}: ${holding.item}`}>
          <tr data-testid="stock-row">
            <td>
              <ItemName
                courses={courses}
                item={courseItemOf(holding)}
                place={place}
              />
            </td>
            <td>{holding.quality === null ? '' : String(holding.quality)}</td>
            <td>{holding.variant ?? ''}</td>
            <td>{formatCount(holding.quantity)}</td>
          </tr>
          <CourseUnder
            columns={HOLDING_COLUMNS}
            courses={courses}
            item={courseItemOf(holding)}
            place={place}
          />
        </Fragment>
      ))}
    </tbody>
  )
}
