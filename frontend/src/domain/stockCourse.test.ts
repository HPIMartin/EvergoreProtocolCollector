import { describe, expect, it } from 'vitest'

import type { CourseReading, StockCourse } from './stockCourse.ts'
import { readingsOfPeriod } from './stockCourse.ts'

function reading(readAt: string, stadtlager = 1): CourseReading {
  return { readAt: new Date(readAt), stadtlager, gildenlager: 0 }
}

const NEWEST = reading('2026-01-31T04:00:00Z', 1500)
const MIDDLE = reading('2026-01-15T04:00:00Z', 1400)
const EDGE = reading('2026-01-01T04:00:00Z', 1000)
const A_MINUTE_OLDER = reading('2026-01-01T03:59:00Z', 900)
const OLDEST = reading('2025-12-01T04:00:00Z', 800)

function courseOf(...readings: CourseReading[]): StockCourse {
  return { recentFrom: new Date('2026-01-01T04:00:00Z'), readings }
}

describe('the readings of a course in a period', () => {
  it.each([
    [
      'every reading in the served order for all',
      'all' as const,
      [NEWEST, EDGE, A_MINUTE_OLDER, OLDEST],
      [NEWEST, EDGE, A_MINUTE_OLDER, OLDEST],
    ],
    [
      'the readings from the edge on, in the served order, for the recent ones',
      'recent' as const,
      [NEWEST, MIDDLE, EDGE, A_MINUTE_OLDER, OLDEST],
      [NEWEST, MIDDLE, EDGE],
    ],
    [
      'the reading exactly at the edge as a recent one',
      'recent' as const,
      [EDGE],
      [EDGE],
    ],
  ])('gives %s', (_, period, readings, expected) => {
    const course = courseOf(...readings)

    const given = readingsOfPeriod(course, period)

    expect(given).toStrictEqual(expected)
  })
})
