import { describe, expect, it } from 'vitest'

import type { StockItem } from '../domain'

import { MalformedResponse, RequestFailed, Unauthorized } from './apiErrors.ts'
import type { HttpGet } from './httpProtocolApi.ts'
import { httpProtocolApi } from './httpProtocolApi.ts'

const COURSE_BODY = JSON.stringify({
  recentFrom: '2026-01-01T04:00:00Z',
  readings: [
    { readAt: '2026-01-31T04:00:00Z', stadtlager: 1200, gildenlager: 500 },
    { readAt: '2026-01-15T04:00:00.123Z', stadtlager: 0, gildenlager: 0 },
    { readAt: '2026-01-01T04:00:00+00:00', stadtlager: 1500, gildenlager: 0 },
  ],
})

interface Fetched {
  readonly urls: string[]
  readonly get: HttpGet
}

function answering(status: number, body: string | null): Fetched {
  const urls: string[] = []

  return {
    urls,
    get: (url) => {
      urls.push(url)

      return Promise.resolve(new Response(body, { status }))
    },
  }
}

const unusedPost = () => Promise.reject(new Error('the course is only read'))

function apiOver(fetched: Fetched) {
  return httpProtocolApi(fetched.get, unusedPost)
}

function itemOf(
  item: string,
  quality: number | null = null,
  variant: string | null = null,
): StockItem {
  return { item, quality, variant }
}

const wireReading = {
  readAt: '2026-01-31T04:00:00Z',
  stadtlager: 1,
  gildenlager: 2,
}

describe('the HTTP protocol API on a stock course', () => {
  it.each([
    ['an item without quality and variant', itemOf('Zwirn'), 'item=Zwirn'],
    [
      'an item with quality and variant',
      itemOf('Kurzschwert', 100, '+1'),
      'item=Kurzschwert&quality=100&variant=%2B1',
    ],
    [
      'an item with a quality only',
      itemOf('Kurzschwert', 80),
      'item=Kurzschwert&quality=80',
    ],
    [
      'an item with a variant only',
      itemOf('Zwirn', null, '+1'),
      'item=Zwirn&variant=%2B1',
    ],
    [
      'a name with an umlaut and a space',
      itemOf('Großer Ärmel'),
      'item=Gro%C3%9Fer%20%C3%84rmel',
    ],
    ['a name with a plus', itemOf('+1'), 'item=%2B1'],
    [
      'a name with a trailing mark in brackets',
      itemOf('Zwirn (Plan)'),
      'item=Zwirn%20(Plan)',
    ],
    ['a name that starts with a space', itemOf(' (Plan)'), 'item=%20(Plan)'],
    ['a name with an ampersand', itemOf('Rock & Hut'), 'item=Rock%20%26%20Hut'],
  ])('asks the course route for %s', async (_, item, query) => {
    const fetched = answering(200, COURSE_BODY)
    const tested = apiOver(fetched)

    await tested.stockCourse(item)

    expect(fetched.urls).toStrictEqual([`/api/v1/stock/course?${query}`])
  })

  it('reads the moment from which a reading counts as recent and every reading in the served order', async () => {
    const fetched = answering(200, COURSE_BODY)
    const tested = apiOver(fetched)

    const course = await tested.stockCourse(itemOf('Zwirn'))

    expect(course).toStrictEqual({
      recentFrom: new Date('2026-01-01T04:00:00Z'),
      readings: [
        {
          readAt: new Date('2026-01-31T04:00:00Z'),
          stadtlager: 1200,
          gildenlager: 500,
        },
        {
          readAt: new Date('2026-01-15T04:00:00.123Z'),
          stadtlager: 0,
          gildenlager: 0,
        },
        {
          readAt: new Date('2026-01-01T04:00:00Z'),
          stadtlager: 1500,
          gildenlager: 0,
        },
      ],
    })
  })

  it.each([
    ['a body that is no object', '[]'],
    ['no recentFrom', JSON.stringify({ readings: [wireReading] })],
    [
      'a recentFrom that is no text',
      JSON.stringify({ recentFrom: 5, readings: [wireReading] }),
    ],
    [
      'a recentFrom that is no instant',
      JSON.stringify({ recentFrom: 'gestern', readings: [wireReading] }),
    ],
    [
      'no readings field',
      JSON.stringify({ recentFrom: '2026-01-01T04:00:00Z' }),
    ],
    [
      'readings that are no array',
      JSON.stringify({ recentFrom: '2026-01-01T04:00:00Z', readings: {} }),
    ],
    [
      'no reading at all',
      JSON.stringify({ recentFrom: '2026-01-01T04:00:00Z', readings: [] }),
    ],
    [
      'a reading without its readAt',
      bodyOfReading({ stadtlager: 1, gildenlager: 2 }),
    ],
    [
      'a reading whose readAt is no instant',
      bodyOfReading({ readAt: 'gestern', stadtlager: 1, gildenlager: 2 }),
    ],
    [
      'a reading whose readAt is no text',
      bodyOfReading({ readAt: 5, stadtlager: 1, gildenlager: 2 }),
    ],
    [
      'a reading without its stadtlager',
      bodyOfReading({ readAt: wireReading.readAt, gildenlager: 2 }),
    ],
    [
      'a reading without its gildenlager',
      bodyOfReading({ readAt: wireReading.readAt, stadtlager: 1 }),
    ],
    ['a stadtlager of -1', bodyOfReading({ ...wireReading, stadtlager: -1 })],
    ['a gildenlager of -1', bodyOfReading({ ...wireReading, gildenlager: -1 })],
    [
      'a fractional stadtlager',
      bodyOfReading({ ...wireReading, stadtlager: 0.5 }),
    ],
    [
      'a fractional gildenlager',
      bodyOfReading({ ...wireReading, gildenlager: 1.5 }),
    ],
    [
      'a stadtlager as a string',
      bodyOfReading({ ...wireReading, stadtlager: '1' }),
    ],
    [
      'a gildenlager of null',
      bodyOfReading({ ...wireReading, gildenlager: null }),
    ],
  ])('refuses a course body with %s', async (_, body) => {
    const fetched = answering(200, body)
    const tested = apiOver(fetched)

    const reading = tested.stockCourse(itemOf('Zwirn'))

    await expect(reading).rejects.toBeInstanceOf(MalformedResponse)
  })

  it('refuses an answer that is no JSON', async () => {
    const fetched = answering(200, 'Zwirn')
    const tested = apiOver(fetched)

    const reading = tested.stockCourse(itemOf('Zwirn'))

    await expect(reading).rejects.toBeInstanceOf(MalformedResponse)
  })

  it('reports the ended login on a 401', async () => {
    const fetched = answering(401, null)
    const tested = apiOver(fetched)

    const reading = tested.stockCourse(itemOf('Zwirn'))

    await expect(reading).rejects.toBeInstanceOf(Unauthorized)
  })

  it.each([404, 500])('reports a %d as the failed request', async (status) => {
    const fetched = answering(status, null)
    const tested = apiOver(fetched)

    const reading = tested.stockCourse(itemOf('Zwirn'))

    await expect(reading).rejects.toBeInstanceOf(RequestFailed)
  })
})

function bodyOfReading(wire: Record<string, unknown>): string {
  return JSON.stringify({
    recentFrom: '2026-01-01T04:00:00Z',
    readings: [wire],
  })
}
