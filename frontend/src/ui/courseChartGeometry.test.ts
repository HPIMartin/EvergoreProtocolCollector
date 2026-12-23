import { describe, expect, it } from 'vitest'

import type { CourseReading } from '../domain'

import type { ChartMark } from './courseChartGeometry.ts'
import { courseChartGeometry } from './courseChartGeometry.ts'

function reading(
  readAt: string,
  stadtlager: number,
  gildenlager: number,
): CourseReading {
  return { readAt: new Date(readAt), stadtlager, gildenlager }
}

const DAY_ONE = '2026-01-01T04:00:00Z'
const DAY_TWO = '2026-01-02T04:00:00Z'
const DAY_THREE = '2026-01-03T04:00:00Z'
const DAY_FIVE = '2026-01-05T04:00:00Z'

const xOf = (marks: readonly ChartMark[]): number[] =>
  marks.map((mark) => mark.x)

const yOf = (marks: readonly ChartMark[]): number[] =>
  marks.map((mark) => mark.y)

describe('the geometry of a course chart', () => {
  it('places the oldest reading at the left and the newest at the right, whatever the order given', () => {
    const newestFirst = [
      reading(DAY_THREE, 1, 1),
      reading(DAY_TWO, 1, 1),
      reading(DAY_ONE, 1, 1),
    ]

    const tested = courseChartGeometry(newestFirst)

    const places = xOf(tested.stadtlager)

    expect(places).toStrictEqual([0, 50, 100])
  })

  it('places a reading by its moment between the first and the last, not by its rank', () => {
    const readings = [
      reading(DAY_ONE, 1, 1),
      reading(DAY_TWO, 1, 1),
      reading(DAY_FIVE, 1, 1),
    ]

    const tested = courseChartGeometry(readings)

    const places = xOf(tested.gildenlager)

    expect(places).toStrictEqual([0, 25, 100])
  })

  it('keeps the place of a reading one minute after the first in 30 days unrounded', () => {
    const readings = [
      reading('2026-01-01T04:00:00Z', 1, 1),
      reading('2026-01-01T04:01:00Z', 1, 1),
      reading('2026-01-31T04:00:00Z', 1, 1),
    ]

    const tested = courseChartGeometry(readings)

    const places = xOf(tested.stadtlager)

    expect(places[1]).toBeCloseTo(100 / (30 * 24 * 60), 12)
  })

  it('places a quantity from 0 at the foot to the highest of the storage at the top', () => {
    const readings = [
      reading(DAY_ONE, 0, 0),
      reading(DAY_TWO, 750, 0),
      reading(DAY_THREE, 1500, 0),
    ]

    const tested = courseChartGeometry(readings)

    const heights = yOf(tested.stadtlager)

    expect(heights).toStrictEqual([100, 50, 0])
  })

  it('uses one scale for both storages, set by the highest quantity of either', () => {
    const readings = [reading(DAY_ONE, 100, 400), reading(DAY_TWO, 200, 0)]

    const tested = courseChartGeometry(readings)

    const scale = {
      highest: tested.highest,
      stadtlager: yOf(tested.stadtlager),
      gildenlager: yOf(tested.gildenlager),
    }

    expect(scale).toStrictEqual({
      highest: 400,
      stadtlager: [75, 50],
      gildenlager: [0, 100],
    })
  })

  it('keeps every quantity at the foot where all quantities are 0', () => {
    const readings = [reading(DAY_ONE, 0, 0), reading(DAY_TWO, 0, 0)]

    const tested = courseChartGeometry(readings)

    const scale = {
      highest: tested.highest,
      stadtlager: yOf(tested.stadtlager),
      gildenlager: yOf(tested.gildenlager),
    }

    expect(scale).toStrictEqual({
      highest: 0,
      stadtlager: [100, 100],
      gildenlager: [100, 100],
    })
  })

  it('names the first and the last moment', () => {
    const readings = [
      reading(DAY_THREE, 1, 1),
      reading(DAY_ONE, 1, 1),
      reading(DAY_TWO, 1, 1),
    ]

    const tested = courseChartGeometry(readings)

    const moments = [tested.first, tested.last]

    expect(moments).toStrictEqual([new Date(DAY_ONE), new Date(DAY_THREE)])
  })

  it.each([
    ['no reading', []],
    ['one reading', [reading(DAY_ONE, 1, 1)]],
  ])('refuses %s, which has no line to draw', (_, readings) => {
    const drawing = () => courseChartGeometry(readings)

    expect(drawing).toThrow('at least two readings')
  })
})
