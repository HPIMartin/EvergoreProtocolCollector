import { describe, expect, it } from 'vitest'

import {
  Forbidden,
  MalformedResponse,
  RequestFailed,
  Unauthorized,
} from './apiErrors.ts'
import type { HttpGet } from './httpProtocolApi.ts'
import type { HttpPut } from './httpThresholdsApi.ts'
import { httpThresholdsApi } from './httpThresholdsApi.ts'

const THRESHOLDS_BODY = JSON.stringify({
  items: [
    { item: 'Eisenbarren', threshold: 600, shown: true },
    { item: 'Kristall', threshold: null, shown: false },
    {
      item: 'Kurzschwert',
      quality: 100,
      variant: '+1',
      threshold: 3,
      shown: null,
    },
  ],
})

interface Sent {
  readonly url: string
  readonly body: string
}

interface Fetched {
  readonly urls: string[]
  readonly sent: Sent[]
  readonly get: HttpGet
  readonly put: HttpPut
}

function answering(status: number, body: string | null): Fetched {
  const urls: string[] = []
  const sent: Sent[] = []

  return {
    urls,
    sent,
    get: (url) => {
      urls.push(url)

      return Promise.resolve(new Response(body, { status }))
    },
    put: (url, sentBody) => {
      sent.push({ url, body: sentBody })

      return Promise.resolve(new Response(body, { status }))
    },
  }
}

describe('the HTTP thresholds API', () => {
  it('reads the items the page offers from the thresholds route', async () => {
    const fetched = answering(200, THRESHOLDS_BODY)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const offered = await tested.thresholds()

    expect(fetched.urls).toStrictEqual(['/api/v1/thresholds'])
    expect(offered).toStrictEqual([
      {
        item: 'Eisenbarren',
        quality: null,
        variant: null,
        threshold: 600,
        shown: true,
      },
      {
        item: 'Kristall',
        quality: null,
        variant: null,
        threshold: null,
        shown: false,
      },
      {
        item: 'Kurzschwert',
        quality: 100,
        variant: '+1',
        threshold: 3,
        shown: null,
      },
    ])
  })

  it.each([
    [401, Unauthorized],
    [403, Forbidden],
    [500, RequestFailed],
  ])('refuses the offer the service answers %d', async (status, error) => {
    const fetched = answering(status, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const read = tested.thresholds()

    await expect(read).rejects.toBeInstanceOf(error)
  })

  it.each([
    ['a body that is no JSON', 'viel'],
    ['an answer with no items', '{}'],
    ['an item with no name', '{"items":[{"threshold":null}]}'],
    [
      'a threshold that is no number',
      '{"items":[{"item":"A","threshold":"x"}]}',
    ],
    ['a threshold that is missing', '{"items":[{"item":"Eisenbarren"}]}'],
    ['a threshold of 0', '{"items":[{"item":"A","threshold":0}]}'],
    ['a threshold with a fraction', '{"items":[{"item":"A","threshold":2.5}]}'],
    [
      'a threshold above 1.000.000',
      '{"items":[{"item":"A","threshold":1000001}]}',
    ],
  ])('refuses %s as a malformed answer', async (_what, body) => {
    const fetched = answering(200, body)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const read = tested.thresholds()

    await expect(read).rejects.toBeInstanceOf(MalformedResponse)
  })

  it.each([
    ['a shown that is missing', '{"items":[{"item":"A","threshold":null}]}'],
    [
      'a shown that is no boolean',
      '{"items":[{"item":"A","threshold":null,"shown":"ja"}]}',
    ],
    ['a shown of 1', '{"items":[{"item":"A","threshold":null,"shown":1}]}'],
  ])('refuses an offer with %s as a malformed answer', async (_what, body) => {
    const fetched = answering(200, body)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const read = tested.thresholds()

    await expect(read).rejects.toBeInstanceOf(MalformedResponse)
  })

  it('puts a choice with its item, quality and variant to the route of the choices and no threshold', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setShown(
      { item: 'Kurzschwert', quality: 100, variant: '+1' },
      true,
    )

    expect(fetched.sent).toStrictEqual([
      {
        url: '/api/v1/thresholds/shown',
        body: '{"item":"Kurzschwert","quality":100,"variant":"+1","shown":true}',
      },
    ])
  })

  it('puts a choice to take an item off the stock page, leaving out the quality and the variant it has none of', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setShown(
      { item: 'Zwirn', quality: null, variant: null },
      false,
    )

    expect(fetched.sent[0]?.body).toBe('{"item":"Zwirn","shown":false}')
  })

  it.each([
    [400, RequestFailed],
    [401, Unauthorized],
    [403, Forbidden],
    [500, RequestFailed],
  ])('refuses the choice the service answers %d', async (status, error) => {
    const fetched = answering(status, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const choosing = tested.setShown(
      { item: 'Zwirn', quality: null, variant: null },
      true,
    )

    await expect(choosing).rejects.toBeInstanceOf(error)
  })

  it('puts a threshold with its item, quality and variant to the thresholds route', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setThreshold(
      { item: 'Kurzschwert', quality: 100, variant: '+1' },
      3,
    )

    expect(fetched.sent).toStrictEqual([
      {
        url: '/api/v1/thresholds',
        body: '{"item":"Kurzschwert","quality":100,"variant":"+1","threshold":3}',
      },
    ])
  })

  it('leaves out the quality and the variant of an item that has none', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setThreshold(
      { item: 'Eisenbarren', quality: null, variant: null },
      600,
    )

    expect(fetched.sent[0]?.body).toBe('{"item":"Eisenbarren","threshold":600}')
  })

  it('puts the threshold 1.000.000 as 1000000', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setThreshold(
      { item: 'Eisenbarren', quality: null, variant: null },
      1000000,
    )

    expect(fetched.sent[0]?.body).toBe(
      '{"item":"Eisenbarren","threshold":1000000}',
    )
  })

  it('puts a threshold of null to remove it', async () => {
    const fetched = answering(204, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    await tested.setThreshold(
      { item: 'Eisenbarren', quality: null, variant: null },
      null,
    )

    expect(fetched.sent[0]?.body).toBe(
      '{"item":"Eisenbarren","threshold":null}',
    )
  })

  it.each([
    [400, RequestFailed],
    [401, Unauthorized],
    [403, Forbidden],
    [500, RequestFailed],
  ])('refuses the setting the service answers %d', async (status, error) => {
    const fetched = answering(status, null)
    const tested = httpThresholdsApi(fetched.get, fetched.put)

    const setting = tested.setThreshold(
      { item: 'Eisenbarren', quality: null, variant: null },
      600,
    )

    await expect(setting).rejects.toBeInstanceOf(error)
  })
})
