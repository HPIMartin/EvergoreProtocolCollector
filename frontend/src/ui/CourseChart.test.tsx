import { cleanup, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import type { CourseReading, CourseStorage } from '../domain'

import { CourseChart } from './CourseChart.tsx'

function reading(
  readAt: string,
  stadtlager: number,
  gildenlager: number,
): CourseReading {
  return { readAt: new Date(readAt), stadtlager, gildenlager }
}

const NEWEST_FIRST = [
  reading('2026-01-03T04:00:00Z', 1200, 500),
  reading('2026-01-02T04:00:00Z', 1000, 500),
  reading('2026-01-01T04:00:00Z', 1500, 0),
]

const WITH_A_WIDE_GAP = [
  reading('2026-01-04T04:00:00Z', 50, 100),
  reading('2026-01-02T04:00:00Z', 50, 200),
  reading('2026-01-01T04:00:00Z', 200, 100),
]

const ZEROS_ONLY = [
  reading('2026-01-02T04:00:00Z', 0, 0),
  reading('2026-01-01T04:00:00Z', 0, 0),
]

const ON_EACH_OTHER = [
  reading('2026-01-02T04:00:00Z', 70, 70),
  reading('2026-01-01T04:00:00Z', 30, 30),
]

const MICRO = 1_000_000

const rounded = (value: number): number => Math.round(value * MICRO) / MICRO

function percentOf(element: Element, attribute: string): number {
  const text = element.getAttribute(attribute) ?? ''

  return text.endsWith('%') ? rounded(Number.parseFloat(text)) : Number.NaN
}

function pointsOf(storage: CourseStorage) {
  return screen
    .queryAllByTestId(`course-chart-point-${storage}`)
    .map((point) => ({ x: percentOf(point, 'x'), y: percentOf(point, 'y') }))
}

function segmentsOf(storage: CourseStorage) {
  return screen
    .queryAllByTestId(`course-chart-line-${storage}`)
    .flatMap((line) => Array.from(line.querySelectorAll('line')))
    .map((segment) => ({
      from: { x: percentOf(segment, 'x1'), y: percentOf(segment, 'y1') },
      to: { x: percentOf(segment, 'x2'), y: percentOf(segment, 'y2') },
    }))
}

const textOf = (testId: string): string | undefined =>
  screen.queryByTestId(testId)?.textContent

const sizeOf = (storage: CourseStorage, attribute: string): number =>
  Number(
    screen
      .queryAllByTestId(`course-chart-point-${storage}`)[0]
      ?.firstElementChild?.getAttribute(attribute),
  )

describe('CourseChart', () => {
  afterEach(cleanup)

  it('places each point by its moment and its quantity, oldest at the left, on one scale for both storages', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const placed = {
      stadtlager: pointsOf('stadtlager'),
      gildenlager: pointsOf('gildenlager'),
    }

    expect(placed).toStrictEqual({
      stadtlager: [
        { x: 0, y: 0 },
        { x: 50, y: 33.333333 },
        { x: 100, y: 20 },
      ],
      gildenlager: [
        { x: 0, y: 100 },
        { x: 50, y: 66.666667 },
        { x: 100, y: 66.666667 },
      ],
    })
  })

  it('keeps the place of a point unrounded, down to one minute in 30 days', () => {
    render(
      <CourseChart
        readings={[
          reading('2026-01-31T04:00:00Z', 1, 1),
          reading('2026-01-01T04:01:00Z', 1, 1),
          reading('2026-01-01T04:00:00Z', 1, 1),
        ]}
      />,
    )

    const places = screen
      .queryAllByTestId('course-chart-point-stadtlager')
      .map((point) => Number.parseFloat(point.getAttribute('x') ?? ''))
    const secondPlace = places[1]

    expect(secondPlace).toBeCloseTo(100 / (30 * 24 * 60), 9)
  })

  it('draws a line per storage as one straight segment between each two neighbouring points', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const lines = {
      stadtlager: segmentsOf('stadtlager'),
      gildenlager: segmentsOf('gildenlager'),
    }

    expect(lines).toStrictEqual({
      stadtlager: [
        { from: { x: 0, y: 0 }, to: { x: 50, y: 33.333333 } },
        { from: { x: 50, y: 33.333333 }, to: { x: 100, y: 20 } },
      ],
      gildenlager: [
        { from: { x: 0, y: 100 }, to: { x: 50, y: 66.666667 } },
        { from: { x: 50, y: 66.666667 }, to: { x: 100, y: 66.666667 } },
      ],
    })
  })

  it('runs a line straight over a wide gap in time, with no point between', () => {
    render(<CourseChart readings={WITH_A_WIDE_GAP} />)

    const stadtlager = {
      points: pointsOf('stadtlager').map((point) => point.x),
      segments: segmentsOf('stadtlager').map((segment) => [
        segment.from.x,
        segment.to.x,
      ]),
    }

    expect(stadtlager).toStrictEqual({
      points: [0, 33.333333, 100],
      segments: [
        [0, 33.333333],
        [33.333333, 100],
      ],
    })
  })

  it('tells the storages apart by more than colour: a circle for the Stadtlager, a square for the Gildenlager', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const shapes = (storage: CourseStorage) =>
      screen
        .queryAllByTestId(`course-chart-point-${storage}`)
        .map((point) => point.firstElementChild?.tagName)

    const drawn = {
      stadtlager: shapes('stadtlager'),
      gildenlager: shapes('gildenlager'),
    }

    expect(drawn).toStrictEqual({
      stadtlager: ['circle', 'circle', 'circle'],
      gildenlager: ['rect', 'rect', 'rect'],
    })
  })

  it('draws marks of at most 8px, so that nights 10px apart stay apart as single marks', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const sizes = {
      circle: sizeOf('stadtlager', 'r') * 2,
      square: sizeOf('gildenlager', 'width'),
    }

    expect(sizes.circle).toBeLessThanOrEqual(8)
    expect(sizes.square).toBeLessThanOrEqual(8)
  })

  it('draws the marks of the legend as large as those of the points', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const legend = screen.queryByTestId('course-chart-legend')
    const legendSizes = {
      circle: Number(legend?.querySelector('circle')?.getAttribute('r')),
      square: Number(legend?.querySelector('rect')?.getAttribute('width')),
    }
    const pointSizes = {
      circle: sizeOf('stadtlager', 'r'),
      square: sizeOf('gildenlager', 'width'),
    }

    expect(legendSizes.circle).toBeGreaterThan(0)
    expect(legendSizes.square).toBeGreaterThan(0)
    expect(legendSizes).toStrictEqual(pointSizes)
  })

  it('keeps both marks visible where the lines lie on each other: the smaller square after the larger circle', () => {
    render(<CourseChart readings={ON_EACH_OTHER} />)

    const order = screen
      .queryAllByTestId(/^course-chart-point-/)
      .map((point) => point.getAttribute('data-testid'))

    const circle = sizeOf('stadtlager', 'r') * 2
    const square = sizeOf('gildenlager', 'width')

    expect(order).toStrictEqual([
      'course-chart-point-stadtlager',
      'course-chart-point-stadtlager',
      'course-chart-point-gildenlager',
      'course-chart-point-gildenlager',
    ])
    expect(circle).toBeGreaterThan(square)
  })

  it('draws one hairline at the foot, from the left end to the right end', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const foot = screen.queryAllByTestId('course-chart-foot').map((line) => ({
      from: { x: percentOf(line, 'x1'), y: percentOf(line, 'y1') },
      to: { x: percentOf(line, 'x2'), y: percentOf(line, 'y2') },
    }))

    expect(foot).toStrictEqual([
      { from: { x: 0, y: 100 }, to: { x: 100, y: 100 } },
    ])
  })

  it('lays both lines at the foot where every quantity is 0', () => {
    render(<CourseChart readings={ZEROS_ONLY} />)

    const heights = [...pointsOf('stadtlager'), ...pointsOf('gildenlager')].map(
      (point) => point.y,
    )

    expect(heights).toStrictEqual([100, 100, 100, 100])
  })

  it('names both storages in a legend', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const names = Array.from(
      screen.queryByTestId('course-chart-legend')?.querySelectorAll('li') ?? [],
    ).map((item) => item.textContent)

    expect(names).toStrictEqual(['Stadtlager', 'Gildenlager'])
  })

  it('draws beside each name in the legend the mark and the line of that storage', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const legended = Array.from(
      screen.queryByTestId('course-chart-legend')?.querySelectorAll('li') ?? [],
    ).map((item) => ({
      name: item.textContent,
      shape: item.querySelector('.course-chart__point')?.firstElementChild
        ?.tagName,
      lineClass: item.querySelector('line')?.getAttribute('class'),
    }))
    const drawn = (storage: CourseStorage) => ({
      shape: screen.queryAllByTestId(`course-chart-point-${storage}`)[0]
        ?.firstElementChild?.tagName,
      lineClass: screen
        .queryAllByTestId(`course-chart-line-${storage}`)[0]
        ?.querySelector('line')
        ?.getAttribute('class'),
    })

    expect(legended).toStrictEqual([
      { name: 'Stadtlager', ...drawn('stadtlager') },
      { name: 'Gildenlager', ...drawn('gildenlager') },
    ])
  })

  it('hides the drawing of each legend entry from a screen reader, the name being the entry', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const hidden = Array.from(
      screen.queryByTestId('course-chart-legend')?.querySelectorAll('li') ?? [],
    ).map((item) => item.querySelector('svg')?.getAttribute('aria-hidden'))

    expect(hidden).toStrictEqual(['true', 'true'])
  })

  it('names 0 at the foot and the highest quantity of either storage at the top, in German notation', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const scale = {
      top: textOf('course-chart-scale-top'),
      foot: textOf('course-chart-scale-foot'),
    }

    expect(scale).toStrictEqual({ top: '1.500', foot: '0' })
  })

  it('names no quantity but 0 where every quantity is 0', () => {
    render(<CourseChart readings={ZEROS_ONLY} />)

    const named = screen
      .queryAllByTestId(/^course-chart-scale-/)
      .map((label) => label.textContent)

    expect(named).toStrictEqual(['0'])
  })

  it('names the first and the last moment in Berlin time, below the left and the right end', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const moments = {
      first: textOf('course-chart-moment-first'),
      last: textOf('course-chart-moment-last'),
    }

    expect(moments).toStrictEqual({
      first: '01.01.2026 05:00',
      last: '03.01.2026 05:00',
    })
  })

  it('names nothing else: no other quantity or moment, no title, no text in the drawing', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const chart = screen.queryByTestId('course-chart')

    const named = {
      text: chart?.textContent,
      inDrawing: chart?.querySelectorAll(
        'svg text, svg title, svg desc, [title]',
      ).length,
    }

    expect(named).toStrictEqual({
      text: 'StadtlagerGildenlager1.500001.01.2026 05:0003.01.2026 05:00',
      inDrawing: 0,
    })
  })

  it('is an image with a German name for what it shows', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const names = screen
      .queryAllByRole('img')
      .map((image) => image.getAttribute('aria-label'))

    expect(names).toStrictEqual([
      'Verlauf des Bestands: je eine Linie für das Stadtlager und das Gildenlager',
    ])
  })

  it('offers no keyboard stop', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const stops = screen
      .queryByTestId('course-chart')
      ?.querySelectorAll('a[href], button, input, select, textarea, [tabindex]')

    expect(stops?.length).toBe(0)
  })

  it('carries no inline style, which belongs to the stylesheet', () => {
    render(<CourseChart readings={NEWEST_FIRST} />)

    const styled = screen
      .queryByTestId('course-chart')
      ?.querySelectorAll('[style]')

    expect(styled?.length).toBe(0)
  })
})
