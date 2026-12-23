import type { CourseReading } from '../domain'

export interface ChartMark {
  readonly x: number
  readonly y: number
}

export interface CourseChartGeometry {
  readonly stadtlager: readonly ChartMark[]
  readonly gildenlager: readonly ChartMark[]
  readonly highest: number
  readonly first: Date
  readonly last: Date
}

const WHOLE = 100

export function courseChartGeometry(
  readings: readonly CourseReading[],
): CourseChartGeometry {
  const oldestFirst = [...readings].sort(
    (earlier, later) => earlier.readAt.getTime() - later.readAt.getTime(),
  )
  const [oldest, ...later] = oldestFirst
  const newest = later.at(-1)
  if (oldest === undefined || newest === undefined) {
    throw new Error('A course chart needs at least two readings')
  }
  const first = oldest.readAt.getTime()
  const last = newest.readAt.getTime()
  const highest = Math.max(
    ...oldestFirst.flatMap((reading) => [
      reading.stadtlager,
      reading.gildenlager,
    ]),
  )

  const xOf = (reading: CourseReading): number =>
    ((reading.readAt.getTime() - first) / (last - first)) * WHOLE
  const yOf = (quantity: number): number =>
    highest === 0 ? WHOLE : (1 - quantity / highest) * WHOLE

  return {
    stadtlager: oldestFirst.map((reading) => ({
      x: xOf(reading),
      y: yOf(reading.stadtlager),
    })),
    gildenlager: oldestFirst.map((reading) => ({
      x: xOf(reading),
      y: yOf(reading.gildenlager),
    })),
    highest,
    first: new Date(first),
    last: new Date(last),
  }
}
