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
    { storage: 'stadtlager', item: 'Eisenbarren', quantity: 1500 },
    {
      storage: 'gildenlager',
      item: 'Kristall',
      quantity: 240,
    },
    {
      storage: 'stadtlager',
      item: 'Kurzschwert',
      quality: 100,
      variant: '+1',
      quantity: 2,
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

function servingStock(stock: Answer, failure: Answer): RecordingFetch {
  return answering((url) => (url === '/api/v1/stock' ? stock : failure))
}

describe('the HTTP protocol API on the stock', () => {
  it('reads the newest stock and the moment of the last failed reading from their routes', async () => {
    const fetched = servingStock(
      { status: 200, body: STOCK_BODY },
      { status: 200, body: FAILURE_BODY },
    )
    const tested = httpProtocolApi(fetched.get, fetched.post)

    await tested.stock()

    const asked = [...fetched.urls].sort()

    expect(asked).toStrictEqual(['/api/v1/stock', '/api/v1/stock/last-failure'])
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
        { item: 'Eisenbarren', quality: null, variant: null, quantity: 1500 },
        { item: 'Kurzschwert', quality: 100, variant: '+1', quantity: 2 },
      ],
      gildenlager: [
        { item: 'Kristall', quality: null, variant: null, quantity: 240 },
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
