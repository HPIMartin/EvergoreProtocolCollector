import { useRef, useState } from 'react'

import type { ProtocolApi } from '../api'
import type {
  CoursePeriod,
  CourseReading,
  CourseStorage,
  StockCourse,
  StockItem,
} from '../domain'
import { nameOfItem, readingsOfPeriod } from '../domain'
import { CourseChart, formatCount, formatTimestamp, OptionSwitch } from '../ui'
import type { SwitchOption } from '../ui'

import { LoadedView } from './LoadedView.tsx'
import { requestKeyOf } from './requestKey.ts'
import { useLoad } from './useLoad.ts'

const READ_ONCE = 'In diesem Zeitraum wurde der Bestand nur einmal gelesen.'

const PERIODS: readonly SwitchOption<CoursePeriod>[] = [
  { value: 'recent', label: 'Letzte 30 Tage' },
  { value: 'all', label: 'Alles' },
]

export type CoursePlace = CourseStorage | 'warnings'

interface OpenCourse {
  readonly place: CoursePlace
  readonly item: StockItem
}

export interface CourseOpening {
  readonly api: ProtocolApi
  readonly isOpen: (place: CoursePlace, item: StockItem) => boolean
  readonly toggle: (
    place: CoursePlace,
    item: StockItem,
    opener: HTMLButtonElement,
  ) => void
  readonly close: () => void
}

export function courseItemOf(entry: StockItem): StockItem {
  return { item: entry.item, quality: entry.quality, variant: entry.variant }
}

export function useCourseOpening(api: ProtocolApi): CourseOpening {
  const [open, setOpen] = useState<OpenCourse | null>(null)
  const opener = useRef<HTMLButtonElement | null>(null)

  const isOpen = (place: CoursePlace, item: StockItem): boolean =>
    open !== null && open.place === place && sameItem(open.item, item)

  return {
    api,
    isOpen,
    toggle: (place, item, button) => {
      if (isOpen(place, item)) {
        setOpen(null)
      } else {
        opener.current = button
        setOpen({ place, item })
      }
    },
    close: () => {
      setOpen(null)
      opener.current?.focus()
    },
  }
}

function sameItem(first: StockItem, second: StockItem): boolean {
  return (
    first.item === second.item &&
    first.quality === second.quality &&
    first.variant === second.variant
  )
}

interface CourseEntryProps {
  readonly place: CoursePlace
  readonly item: StockItem
  readonly courses: CourseOpening
}

export function ItemName({ place, item, courses }: CourseEntryProps) {
  return (
    <button
      aria-expanded={courses.isOpen(place, item)}
      aria-label={`Verlauf von ${nameOfItem(item)}`}
      className="item-name"
      onClick={(event) => {
        courses.toggle(place, item, event.currentTarget)
      }}
      type="button"
    >
      {item.item}
    </button>
  )
}

export function CourseUnder({
  place,
  item,
  courses,
  columns,
}: CourseEntryProps & { readonly columns: number }) {
  return courses.isOpen(place, item) ? (
    <CourseRow columns={columns} courses={courses} item={item} />
  ) : null
}

interface CourseRowProps {
  readonly item: StockItem
  readonly courses: CourseOpening
  readonly columns: number
}

function CourseRow({ item, courses, columns }: CourseRowProps) {
  const load = useLoad(
    () => courses.api.stockCourse(item),
    requestKeyOf('stock-course', JSON.stringify(item)),
  )

  return (
    <tr className="stock-course" data-testid="stock-course">
      <td colSpan={columns}>
        <div className="stock-course__head">
          <h3 data-testid="stock-course-heading">
            {`Verlauf: ${nameOfItem(item)}`}
          </h3>
          <button
            data-testid="stock-course-close"
            onClick={courses.close}
            type="button"
          >
            Verlauf schließen
          </button>
        </div>
        <LoadedView load={load}>
          {(course) => <CourseBody course={course} />}
        </LoadedView>
      </td>
    </tr>
  )
}

function CourseBody({ course }: { readonly course: StockCourse }) {
  const [period, setPeriod] = useState<CoursePeriod>('recent')
  const readings = readingsOfPeriod(course, period)

  return (
    <>
      <OptionSwitch
        legend="Zeitraum"
        name="course-period"
        onSelect={setPeriod}
        options={PERIODS}
        selected={period}
      />
      {readings.length < 2 ? (
        <p>{READ_ONCE}</p>
      ) : (
        <CourseChart readings={readings} />
      )}
      <Readings readings={readings} />
    </>
  )
}

function Readings({
  readings,
}: {
  readonly readings: readonly CourseReading[]
}) {
  return (
    <table
      className="stock-course__readings"
      data-testid="stock-course-readings"
    >
      <thead>
        <tr>
          <th>Zeitpunkt</th>
          <th>Stadtlager</th>
          <th>Gildenlager</th>
        </tr>
      </thead>
      <tbody>
        {readings.map((reading) => (
          <tr
            data-testid="stock-course-reading"
            key={reading.readAt.toISOString()}
          >
            <td>{formatTimestamp(reading.readAt.toISOString())}</td>
            <td>{formatCount(reading.stadtlager)}</td>
            <td>{formatCount(reading.gildenlager)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
