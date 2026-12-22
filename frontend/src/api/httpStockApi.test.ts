import { describe, expect, it } from 'vitest'

import {
  Forbidden,
  MalformedResponse,
  RequestFailed,
  Unauthorized,
} from './apiErrors.ts'
import type { HttpGet, HttpPost } from './httpProtocolApi.ts'
import { httpProtocolApi } from './httpProtocolApi.ts'

const STOCK_BODY = JSON.stringify({
  readAt: '2026-01-02T04:00:00Z',
  gildenkasse: 3000,
  holdings: [
    {
      storage: 'stadtlager',
      item: 'Eisenbarren',
      category: 'Rohstoffe',
      quantity: 1500,
      shown: false,
    },
    {
      storage: 'gildenlager',
      item: 'Kristall',
      quantity: 240,
      shown: true,
    },
    {
      storage: 'stadtlager',
      item: 'Kurzschwert',
      quality: 100,
      variant: '+1',
      category: 'Schwerter [2H]',
      quantity: 2,
      shown: true,
    },
  ],
})

const NO_FAILURE_BODY = JSON.stringify({ failedAt: null })

const FAILURE_BODY = JSON.stringify({ failedAt: '2026-01-03T04:00:00.123Z' })

interface Answer {
  readonly status: number
  readonly body: string | null
}

interface RecordingFetch {
  readonly urls: string[]
  readonly get: HttpGet
  readonly post: HttpPost
}

function answering(answerFor: (url: string) => Answer): RecordingFetch {
  const urls: string[] = []

  return {
    urls,
    get: (url) => {
      urls.push(url)
      const answer = answerFor(url)

      return Promise.resolve(new Response(answer.body, answer))
    },
    post: () => Promise.reject(new Error('the stock is only read')),
  }
}

const NO_WARNINGS_BODY = JSON.stringify({ warnings: [] })

const WARNINGS_BODY = JSON.stringify({
  warnings: [
    { item: 'Eisenbarren', quantity: 550, threshold: 551 },
    {
      item: 'Kurzschwert',
      quality: 100,
      variant: '+1',
      quantity: 2,
      threshold: 3,
    },
  ],
})

function servingStock(
  stock: Answer,
  failure: Answer,
  warnings: Answer = { status: 200, body: NO_WARNINGS_BODY },
): RecordingFetch {
  return answering((url) => {
    if (url === '/api/v1/stock') {
      return stock
    }

    return url === '/api/v1/stock/warnings' ? warnings : failure
  })
}

describe('the HTTP protocol API on the stock', () => {
  it('reads the restock warnings beside the stock, each item with its quality, variant, quantity and threshold', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
      { status: 200, body: WARNINGS_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page.warnings).toStrictEqual([
      {
        item: 'Eisenbarren',
        quality: null,
        variant: null,
        quantity: 550,
        threshold: 551,
      },
      {
        item: 'Kurzschwert',
        quality: 100,
        variant: '+1',
        quantity: 2,
        threshold: 3,
      },
    ])
  })

  it('reads no warning where the service names none', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page.warnings).toStrictEqual([])
  })

  it('reads the warnings also where no reading is kept', async () => {
    const fetched = servingStock(
      { status: 404, body: null },
      { status: 200, body: NO_FAILURE_BODY },
      { status: 200, body: WARNINGS_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page.warnings).toHaveLength(2)
  })

  it.each([
    [401, Unauthorized],
    [403, Forbidden],
    [500, RequestFailed],
  ])('reports the warnings route answered %d', async (status, error) => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
      { status, body: null },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(error)
  })

  it.each([
    ['no warnings', '{}'],
    [
      'a warning without its quantity',
      '{"warnings":[{"item":"A","threshold":1}]}',
    ],
    [
      'a warning without its threshold',
      '{"warnings":[{"item":"A","quantity":1}]}',
    ],
    [
      'a warning without its item',
      '{"warnings":[{"quantity":0,"threshold":1}]}',
    ],
    [
      'a quantity that is no number',
      '{"warnings":[{"item":"A","quantity":"x","threshold":1}]}',
    ],
    [
      'a negative quantity',
      '{"warnings":[{"item":"A","quantity":-1,"threshold":1}]}',
    ],
    [
      'a fractional quantity',
      '{"warnings":[{"item":"A","quantity":0.5,"threshold":1}]}',
    ],
    [
      'a threshold of 0',
      '{"warnings":[{"item":"A","quantity":0,"threshold":0}]}',
    ],
    [
      'a threshold above 1.000.000',
      '{"warnings":[{"item":"A","quantity":0,"threshold":1000001}]}',
    ],
  ])('refuses a warnings body with %s', async (_, body) => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
      { status: 200, body },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(MalformedResponse)
  })

  it('reads the newest stock and the moment of the last failed reading from their routes', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    await tested.stock()

    const asked = [...fetched.urls].sort()

    expect(asked).toStrictEqual([
      '/api/v1/stock',
      '/api/v1/stock/last-failure',
      '/api/v1/stock/warnings',
    ])
  })

  it('splits the holdings by their storage and keeps the served order in each', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page.stock).toStrictEqual({
      readAt: new Date('2026-01-02T04:00:00Z'),
      gildenkasse: 3000,
      stadtlager: [
        {
          item: 'Eisenbarren',
          quality: null,
          variant: null,
          quantity: 1500,
          category: 'Rohstoffe',
          shown: false,
        },
        {
          item: 'Kurzschwert',
          quality: 100,
          variant: '+1',
          quantity: 2,
          category: 'Schwerter [2H]',
          shown: true,
        },
      ],
      gildenlager: [
        {
          item: 'Kristall',
          quality: null,
          variant: null,
          quantity: 240,
          category: null,
          shown: true,
        },
      ],
    })
  })

  it('reads the moment of the last failed reading', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page.lastFailure).toStrictEqual(new Date('2026-01-03T04:00:00.123Z'))
  })

  it('reads no failure beside the stock where none failed', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect({
      gildenkasse: page.stock?.gildenkasse,
      lastFailure: page.lastFailure,
    }).toStrictEqual({ gildenkasse: 3000, lastFailure: null })
  })

  it('reads no stock, and still the failure, where no reading is kept', async () => {
    const fetched = servingStock(
      { status: 404, body: null },
      { status: 200, body: FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const page = await tested.stock()

    expect(page).toStrictEqual({
      stock: null,
      lastFailure: new Date('2026-01-03T04:00:00.123Z'),
      warnings: [],
    })
  })

  it('reports a refused login on the stock route', async () => {
    const fetched = servingStock(
      { status: 401, body: null },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(Unauthorized)
  })

  it('reports a refused role on the stock route', async () => {
    const fetched = servingStock(
      { status: 403, body: null },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(Forbidden)
  })

  it('reports a failing last-failure route as a failed request', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 500, body: null },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(RequestFailed)
  })

  it.each([
    [
      'a holding of a storage the contract does not name',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [{ storage: 'burglager', item: 'Eisenbarren', quantity: 1 }],
      },
    ],
    ['no readAt', { gildenkasse: 0, holdings: [] }],
    [
      'a gildenkasse as a string',
      { readAt: '2026-01-02T04:00:00Z', gildenkasse: '3000', holdings: [] },
    ],
    [
      'a holding without its quantity',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [{ storage: 'stadtlager', item: 'Eisenbarren' }],
      },
    ],
    [
      'a holding without its shown',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [{ storage: 'stadtlager', item: 'Zwirn', quantity: 1 }],
      },
    ],
    [
      'a holding whose shown is no boolean',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [
          { storage: 'stadtlager', item: 'Zwirn', quantity: 1, shown: 'ja' },
        ],
      },
    ],
    [
      'a holding whose shown is null',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [
          { storage: 'stadtlager', item: 'Zwirn', quantity: 1, shown: null },
        ],
      },
    ],
    [
      'a holding whose category is no text',
      {
        readAt: '2026-01-02T04:00:00Z',
        gildenkasse: 0,
        holdings: [
          {
            storage: 'stadtlager',
            item: 'Zwirn',
            quantity: 1,
            shown: true,
            category: 5,
          },
        ],
      },
    ],
  ])('refuses a stock body with %s', async (_, body) => {
    const fetched = servingStock(
      { status: 200, body: JSON.stringify(body) },
      { status: 200, body: NO_FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(MalformedResponse)
  })

  it('refuses an answer of the last-failure route that names no failedAt', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: '{}' },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    const reading = tested.stock()

    await expect(reading).rejects.toBeInstanceOf(MalformedResponse)
  })
})
