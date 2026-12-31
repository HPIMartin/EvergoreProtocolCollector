import { describe, expect, it } from 'vitest'

import {
  accountsFrom,
  adminStatusFrom,
  bankPageFrom,
  overviewFrom,
  storagePageFrom,
} from './wire.ts'
import { MalformedResponse } from './apiErrors.ts'

const overviewBody = {
  page: 0,
  size: 100,
  totalCount: 2,
  totals: {
    bankWithdrawn: 1400,
    bankDeposited: 3450,
    storageWithdrawn: 200,
    storageDeposited: 500,
    net: 2350,
    donation: 400,
    craftSubsidy: 80,
    balance: 2670,
    storageValue: 620,
    huntDays: 12,
    containsStaleSums: true,
  },
  items: [
    {
      avatar: 'Calix',
      bankWithdrawn: 1200,
      bankDeposited: 3400,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2500,
      donation: 400,
      craftSubsidy: 80,
      balance: 2820,
      huntDays: 12,
      lastBankActivity: '2026-08-04T09:30:00Z',
      lastStorageActivity: '2026-08-05T10:15:00Z',
      staleSumsFrom: null,
      active: true,
    },
    {
      avatar: 'Erde-Eibenlanze',
      bankWithdrawn: 200,
      bankDeposited: 50,
      storageWithdrawn: 0,
      storageDeposited: 0,
      net: -150,
      donation: null,
      craftSubsidy: null,
      balance: null,
      huntDays: null,
      lastBankActivity: null,
      lastStorageActivity: '2026-07-31T21:05:00Z',
      staleSumsFrom: '2026-07-30T01:12:00Z',
      active: false,
    },
  ],
}

const bankBody = {
  page: 1,
  size: 2,
  totalCount: 340,
  items: [
    {
      timestamp: '2026-08-05T10:15:00Z',
      avatar: 'Calix',
      amount: 500,
      transferType: 'DEPOSIT',
    },
  ],
}

const storageBody = {
  page: 0,
  size: 100,
  totalCount: 1,
  items: [
    {
      timestamp: '2026-08-05T10:15:00Z',
      avatar: 'Calix',
      quantity: 3,
      name: 'Erde-Eibenlanze',
      quality: 7,
      transferType: 'WITHDRAWAL',
    },
  ],
}

function envelopeWithout(field: string): Record<string, unknown> {
  return Object.fromEntries(
    Object.entries(overviewBody).filter(([name]) => name !== field),
  )
}

function summaryWithout(field: string): Record<string, unknown> {
  const complete = overviewBody.items[0] as Record<string, unknown>

  return Object.fromEntries(
    Object.entries(complete).filter(([name]) => name !== field),
  )
}

const SUMS = [
  'bankWithdrawn',
  'bankDeposited',
  'storageWithdrawn',
  'storageDeposited',
  'net',
] as const

const NO_SUMS = {
  bankWithdrawn: null,
  bankDeposited: null,
  storageWithdrawn: null,
  storageDeposited: null,
  net: null,
}

const SOME_SUMS = {
  bankWithdrawn: 1,
  bankDeposited: 2,
  storageWithdrawn: 3,
  storageDeposited: 4,
  net: 2,
}

const NO_TOTALS = {
  ...NO_SUMS,
  donation: null,
  craftSubsidy: null,
  balance: null,
  storageValue: null,
  huntDays: null,
}

const TOTALS_WITHOUT_SUMS = {
  ...overviewBody.totals,
  ...NO_TOTALS,
}

describe('the overview wire shape', () => {
  it('reads the guild-wide totals of the envelope', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.totals).toStrictEqual({
      bankWithdrawn: 1400,
      bankDeposited: 3450,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2350,
      donation: 400,
      craftSubsidy: 80,
      balance: 2670,
      storageValue: 620,
      huntDays: 12,
      containsStaleSums: true,
    })
  })

  it('refuses a body without the guild-wide totals', () => {
    const reading = () => overviewFrom(envelopeWithout('totals'))

    expect(reading).toThrow(MalformedResponse)
  })

  it('reads the unpaged total independently of the item count', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.totalCount).toBe(2)
  })

  it('reads each summary with all four ledger sums and its net', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[0]).toStrictEqual({
      avatar: 'Calix',
      bankWithdrawn: 1200,
      bankDeposited: 3400,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2500,
      donation: 400,
      craftSubsidy: 80,
      balance: 2820,
      huntDays: 12,
      lastBankActivity: new Date('2026-08-04T09:30:00Z'),
      lastStorageActivity: new Date('2026-08-05T10:15:00Z'),
      staleSumsFrom: null,
      active: true,
    })
  })

  it('reads a row no recompute has reached as carrying none of its five sums', () => {
    const overview = overviewFrom({
      ...overviewBody,
      totals: { ...overviewBody.totals, ...NO_TOTALS },
      items: [{ ...overviewBody.items[1], ...NO_SUMS }],
    })

    const row = overview.items[0]
    const sums = SUMS.map((field) => row?.[field])

    expect(sums).toStrictEqual([null, null, null, null, null])
  })

  it('reads a page that holds the whole guild with one row not yet computed beside totals without sums', () => {
    const overview = overviewFrom({
      ...overviewBody,
      totals: TOTALS_WITHOUT_SUMS,
      items: [overviewBody.items[0], { ...overviewBody.items[1], ...NO_SUMS }],
    })

    const nets = overview.items.map((row) => row.net)

    expect(nets).toStrictEqual([2500, null])
    expect(overview.totals.net).toBeNull()
  })

  it.each(SUMS)('refuses a row that leaves only its %s absent', (field) => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: TOTALS_WITHOUT_SUMS,
        items: [{ ...overviewBody.items[0], [field]: null }],
      })

    expect(reading).toThrow(
      new RegExp(`without its ${field} but with its other sums`),
    )
  })

  it.each(['donation', 'craftSubsidy', 'balance'])(
    'refuses a row without sums that still carries its %s',
    (field) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totals: TOTALS_WITHOUT_SUMS,
          items: [{ ...overviewBody.items[1], ...NO_SUMS, [field]: 5 }],
        })

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each(SUMS)(
    'refuses a row without flows that leaves only its %s absent',
    (field) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totals: TOTALS_WITHOUT_SUMS,
          items: [{ ...overviewBody.items[1], [field]: null }],
        })

      expect(reading).toThrow(
        new RegExp(`without its ${field} but with its other sums`),
      )
    },
  )

  it.each(SUMS)(
    'refuses totals without flows that leave only their %s absent',
    (field) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totalCount: 3,
          totals: {
            ...overviewBody.totals,
            ...NO_TOTALS,
            ...SOME_SUMS,
            [field]: null,
          },
        })

      expect(reading).toThrow(
        new RegExp(`without its ${field} but with its other sums`),
      )
    },
  )

  it('refuses a row that leaves two of its sums absent but keeps the rest', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: TOTALS_WITHOUT_SUMS,
        items: [
          { ...overviewBody.items[1], storageWithdrawn: null, net: null },
        ],
      })

    expect(reading).toThrow(
      /without its storageWithdrawn, net but with its other sums/,
    )
  })

  it.each(SUMS)(
    'refuses a row that keeps only its %s and leaves the other four sums absent',
    (field) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totals: TOTALS_WITHOUT_SUMS,
          items: [{ ...overviewBody.items[1], ...NO_SUMS, [field]: 7 }],
        })

      expect(reading).toThrow(
        `without its ${SUMS.filter((sum) => sum !== field).join(', ')} but with its other sums`,
      )
    },
  )

  it('refuses a row that omits all five sums rather than reading it as not yet computed', () => {
    const rowWithoutSums = Object.fromEntries(
      Object.entries(overviewBody.items[1] as Record<string, unknown>).filter(
        ([name]) => !(SUMS as readonly string[]).includes(name),
      ),
    )

    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: TOTALS_WITHOUT_SUMS,
        items: [rowWithoutSums],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses totals that omit all five sums rather than reading them as not yet computed', () => {
    const totalsWithoutSumKeys = Object.fromEntries(
      Object.entries(TOTALS_WITHOUT_SUMS).filter(
        ([name]) => !(SUMS as readonly string[]).includes(name),
      ),
    )

    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totalCount: 3,
        totals: totalsWithoutSumKeys,
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a page that holds the whole guild with every row computed while its totals carry no sums', () => {
    const reading = () =>
      overviewFrom({ ...overviewBody, totals: TOTALS_WITHOUT_SUMS })

    expect(reading).toThrow(MalformedResponse)
  })

  it('names the absent sum when a row keeps the other four', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: TOTALS_WITHOUT_SUMS,
        items: [{ ...overviewBody.items[1], net: null }],
      })

    expect(reading).toThrow(/without its net but with its other sums/)
  })

  it('refuses a page whose row is not yet computed while its totals still carry sums', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        items: [
          overviewBody.items[0],
          { ...overviewBody.items[1], ...NO_SUMS },
        ],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('reads totals without sums while a member is not yet computed', () => {
    const overview = overviewFrom({
      ...overviewBody,
      totalCount: 3,
      totals: { ...overviewBody.totals, ...NO_TOTALS },
    })

    const totals = overview.totals
    const sums = SUMS.map((field) => totals[field])

    expect(sums).toStrictEqual([null, null, null, null, null])
  })

  it.each(['donation', 'craftSubsidy', 'balance', 'storageValue'])(
    'refuses totals without sums that still carry their %s',
    (field) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totalCount: 3,
          totals: { ...overviewBody.totals, ...NO_TOTALS, [field]: 5 },
        })

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each(SUMS)('refuses totals that leave only their %s absent', (field) => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totalCount: 3,
        totals: { ...overviewBody.totals, [field]: null },
      })

    expect(reading).toThrow(
      new RegExp(`without its ${field} but with its other sums`),
    )
  })

  it('reads the last activity of both ledgers as instants', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[0]?.lastBankActivity).toStrictEqual(
      new Date('2026-08-04T09:30:00Z'),
    )
  })

  it('reads a ledger the avatar never used as no activity at all', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[1]?.lastBankActivity).toBeNull()
  })

  it('reads both flows of a row', () => {
    const overview = overviewFrom(overviewBody)

    expect([
      overview.items[0]?.donation,
      overview.items[0]?.craftSubsidy,
    ]).toStrictEqual([400, 80])
  })

  it('reads a flow no recompute has produced yet as absent', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[1]?.donation).toBeNull()
  })

  it('refuses a flow that is neither a number nor absent', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        items: [{ ...overviewBody.items[0], donation: 'plenty' }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a row that carries no craft-subsidy field at all rather than reading it as absent', () => {
    const rowWithoutAFlow: Record<string, unknown> = {
      ...overviewBody.items[0],
    }
    delete rowWithoutAFlow['craftSubsidy']

    const reading = () =>
      overviewFrom({ ...overviewBody, items: [rowWithoutAFlow] })

    expect(reading).toThrow(MalformedResponse)
  })

  it("reads the figure before the guild's share of a row as served", () => {
    const overview = overviewFrom(overviewBody)

    expect([
      overview.items[0]?.balance,
      overview.items[1]?.balance,
    ]).toStrictEqual([2820, null])
  })

  it("refuses a row that carries no field for the figure before the guild's share", () => {
    const rowWithoutABalance: Record<string, unknown> = {
      ...overviewBody.items[0],
    }
    delete rowWithoutABalance['balance']

    const reading = () =>
      overviewFrom({ ...overviewBody, items: [rowWithoutABalance] })

    expect(reading).toThrow(MalformedResponse)
  })

  it('reads the hunt days of a row and of the guild, a count of 0 included', () => {
    const overview = overviewFrom({
      ...overviewBody,
      totals: { ...overviewBody.totals, huntDays: 0 },
      items: [overviewBody.items[0], { ...overviewBody.items[1], huntDays: 0 }],
    })

    const rows = overview.items.map((row) => row.huntDays)
    const guild = overview.totals.huntDays

    expect({ rows, guild }).toStrictEqual({ rows: [12, 0], guild: 0 })
  })

  it('reads hunt days not counted yet as absent beside the sums of a counted row', () => {
    const overview = overviewFrom({
      ...overviewBody,
      totals: { ...overviewBody.totals, huntDays: null },
    })

    const rows = overview.items.map((row) => [row.net, row.huntDays])
    const guild = [overview.totals.net, overview.totals.huntDays]

    expect({ rows, guild }).toStrictEqual({
      rows: [
        [2500, 12],
        [-150, null],
      ],
      guild: [2350, null],
    })
  })

  it.each([0, 5])('refuses a row without sums beside %d hunt days', (count) => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: TOTALS_WITHOUT_SUMS,
        items: [{ ...overviewBody.items[1], ...NO_SUMS, huntDays: count }],
      })

    expect(reading).toThrow(/without sums but with its huntDays/)
  })

  it.each([0, 5])(
    'refuses totals without sums beside %d hunt days',
    (count) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totalCount: 3,
          totals: { ...TOTALS_WITHOUT_SUMS, huntDays: count },
        })

      expect(reading).toThrow(/without sums but with its huntDays/)
    },
  )

  it('refuses a row that carries no field for its hunt days rather than reading them as not counted', () => {
    const reading = () =>
      overviewFrom({ ...overviewBody, items: [summaryWithout('huntDays')] })

    expect(reading).toThrow(
      'answered a huntDays that is not a whole number of at least 0',
    )
  })

  it("refuses totals that carry no field for the guild's hunt days", () => {
    const totals = Object.fromEntries(
      Object.entries(overviewBody.totals).filter(
        ([name]) => name !== 'huntDays',
      ),
    )

    const reading = () => overviewFrom({ ...overviewBody, totals })

    expect(reading).toThrow(
      'answered a huntDays that is not a whole number of at least 0',
    )
  })

  it.each([
    { kind: 'negative', count: -1 },
    { kind: 'fractional', count: 2.5 },
  ])('refuses a row whose hunt days are a $kind count, $count', ({ count }) => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        items: [{ ...overviewBody.items[0], huntDays: count }],
      })

    expect(reading).toThrow(
      'answered a huntDays that is not a whole number of at least 0',
    )
  })

  it.each([
    { kind: 'negative', count: -1 },
    { kind: 'fractional', count: 2.5 },
  ])(
    "refuses totals whose guild's hunt days are a $kind count, $count",
    ({ count }) => {
      const reading = () =>
        overviewFrom({
          ...overviewBody,
          totals: { ...overviewBody.totals, huntDays: count },
        })

      expect(reading).toThrow(
        'answered a huntDays that is not a whole number of at least 0',
      )
    },
  )

  it('reads the instant the stale sums of a row come from', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[1]?.staleSumsFrom).toStrictEqual(
      new Date('2026-07-30T01:12:00Z'),
    )
  })

  it('reads a row the last collection refreshed as carrying no stale sums', () => {
    const overview = overviewFrom(overviewBody)

    expect(overview.items[0]?.staleSumsFrom).toBeNull()
  })

  it('reads the activity mark the service gave each row', () => {
    const overview = overviewFrom(overviewBody)

    const marks = overview.items.map((item) => item.active)

    expect(marks).toStrictEqual([true, false])
  })

  it('refuses a summary whose activity mark is not a boolean', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        items: [{ ...overviewBody.items[0], active: 'yes' }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses totals that do not state whether they contain stale sums', () => {
    const { containsStaleSums, ...totalsWithoutTheFlag } = overviewBody.totals
    const reading = () =>
      overviewFrom({ ...overviewBody, totals: totalsWithoutTheFlag })

    expect(reading).toThrow(MalformedResponse)
    expect(containsStaleSums).toBe(true)
  })

  it('refuses totals whose stale-sums statement is not a boolean', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        totals: { ...overviewBody.totals, containsStaleSums: 'yes' },
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([
    'bankWithdrawn',
    'bankDeposited',
    'storageWithdrawn',
    'storageDeposited',
    'net',
    'lastBankActivity',
    'lastStorageActivity',
    'staleSumsFrom',
    'active',
  ])('refuses a summary without its %s', (field) => {
    const reading = () =>
      overviewFrom({ ...overviewBody, items: [summaryWithout(field)] })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a summary whose sums are strings', () => {
    const reading = () =>
      overviewFrom({
        ...overviewBody,
        items: [
          {
            avatar: 'Calix',
            bankWithdrawn: '1200',
            bankDeposited: '3400',
            storageWithdrawn: 200,
            storageDeposited: 500,
            net: 2500,
          },
        ],
      })

    expect(reading).toThrow(MalformedResponse)
  })
})

describe('the bank entry wire shape', () => {
  it('reads the window the server answered with, not the one asked for', () => {
    const page = bankPageFrom(bankBody)

    expect({
      page: page.page,
      size: page.size,
      totalCount: page.totalCount,
    }).toStrictEqual({
      page: 1,
      size: 2,
      totalCount: 340,
    })
  })

  it('reads an entry into the domain shape', () => {
    const page = bankPageFrom(bankBody)

    expect(page.items[0]).toStrictEqual({
      timestamp: new Date('2026-08-05T10:15:00Z'),
      avatar: 'Calix',
      amount: 500,
      transferType: 'DEPOSIT',
    })
  })

  it('reads an empty page of a known avatar', () => {
    const page = bankPageFrom({ page: 0, size: 100, totalCount: 0, items: [] })

    expect(page.items).toStrictEqual([])
  })

  it('refuses an unreadable timestamp', () => {
    const reading = () =>
      bankPageFrom({
        ...bankBody,
        items: [{ ...bankBody.items[0], timestamp: 'yesterday' }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a transfer type the contract does not name', () => {
    const reading = () =>
      bankPageFrom({
        ...bankBody,
        items: [{ ...bankBody.items[0], transferType: 'EINLAGERUNG' }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a total count that is no finite number', () => {
    const reading = () =>
      bankPageFrom({
        page: 0,
        size: 100,
        totalCount: Number.POSITIVE_INFINITY,
        items: [],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body that is not an envelope', () => {
    const reading = () => bankPageFrom([])

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses an envelope whose items are missing', () => {
    const reading = () => bankPageFrom({ page: 0, size: 100, totalCount: 0 })

    expect(reading).toThrow(MalformedResponse)
  })
})

describe('the storage entry wire shape', () => {
  it('reads an entry with its item name, quantity and quality', () => {
    const page = storagePageFrom(storageBody)

    expect(page.items[0]).toStrictEqual({
      timestamp: new Date('2026-08-05T10:15:00Z'),
      avatar: 'Calix',
      quantity: 3,
      name: 'Erde-Eibenlanze',
      quality: 7,
      transferType: 'WITHDRAWAL',
    })
  })

  it('refuses an entry without an item name', () => {
    const reading = () =>
      storagePageFrom({
        ...storageBody,
        items: [{ ...storageBody.items[0], name: null }],
      })

    expect(reading).toThrow(MalformedResponse)
  })
})

const adminStatusBody = {
  lastUpdated: '2026-08-05T10:15:00Z',
  lastSuccessfulScrape: '2026-08-05T10:15:20Z',
  lastScrapeFailure: '2026-08-04T10:15:20Z',
  lastSuccessfulRecompute: '2026-08-05T10:15:30Z',
  lastRecomputeFailure: '2026-08-04T10:15:30Z',
  lastStockReadingFailure: '2026-08-04T10:15:40Z',
  unknownItemNames: ['Unobtainium'],
  failedAvatarNames: ['Alrik', 'Zwerg'],
  roundTrips: [{ avatar: 'Alrik', item: 'Federn', quantity: 100 }],
  roundTripAbstentions: [{ avatar: 'Zwerg', item: 'Erz' }],
  collectionRunningSince: null,
  nextCollectionFrom: null,
  collections: [],
}

describe('the admin status wire shape', () => {
  it('reads the stamp, all five outcome instants and both name lists', () => {
    const status = adminStatusFrom(adminStatusBody)

    expect(status).toStrictEqual({
      lastUpdated: new Date('2026-08-05T10:15:00Z'),
      lastSuccessfulScrape: new Date('2026-08-05T10:15:20Z'),
      lastScrapeFailure: new Date('2026-08-04T10:15:20Z'),
      lastSuccessfulRecompute: new Date('2026-08-05T10:15:30Z'),
      lastRecomputeFailure: new Date('2026-08-04T10:15:30Z'),
      lastStockReadingFailure: new Date('2026-08-04T10:15:40Z'),
      unknownItemNames: ['Unobtainium'],
      failedAvatarNames: ['Alrik', 'Zwerg'],
      roundTrips: [{ avatar: 'Alrik', item: 'Federn', quantity: 100 }],
      roundTripAbstentions: [{ avatar: 'Zwerg', item: 'Erz' }],
      collectionRunningSince: null,
      nextCollectionFrom: null,
      collections: [],
    })
  })

  it('reads a database that never ran a collection as no facts at all', () => {
    const status = adminStatusFrom({
      lastUpdated: null,
      lastSuccessfulScrape: null,
      lastScrapeFailure: null,
      lastSuccessfulRecompute: null,
      lastRecomputeFailure: null,
      lastStockReadingFailure: null,
      unknownItemNames: [],
      failedAvatarNames: [],
      roundTrips: [],
      roundTripAbstentions: [],
      collectionRunningSince: null,
      nextCollectionFrom: null,
      collections: [],
    })

    expect(status).toStrictEqual({
      lastUpdated: null,
      lastSuccessfulScrape: null,
      lastScrapeFailure: null,
      lastSuccessfulRecompute: null,
      lastRecomputeFailure: null,
      lastStockReadingFailure: null,
      unknownItemNames: [],
      failedAvatarNames: [],
      roundTrips: [],
      roundTripAbstentions: [],
      collectionRunningSince: null,
      nextCollectionFrom: null,
      collections: [],
    })
  })

  it('reads since when a collection runs and from when the next start by hand is possible', () => {
    const status = adminStatusFrom({
      ...adminStatusBody,
      collectionRunningSince: '2026-08-05T11:00:00Z',
      nextCollectionFrom: '2026-08-05T12:00:00Z',
    })

    expect({
      running: status.collectionRunningSince,
      next: status.nextCollectionFrom,
    }).toStrictEqual({
      running: new Date('2026-08-05T11:00:00Z'),
      next: new Date('2026-08-05T12:00:00Z'),
    })
  })

  it('refuses a body whose collection start is no instant', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, collectionRunningSince: 'gestern' })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body without the moment the stock reading last failed', () => {
    const reading = () =>
      adminStatusFrom({
        ...adminStatusBody,
        lastStockReadingFailure: undefined,
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body whose stock reading failure is no instant', () => {
    const reading = () =>
      adminStatusFrom({
        ...adminStatusBody,
        lastStockReadingFailure: 'gestern',
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body without the moment of the next start by hand', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, nextCollectionFrom: undefined })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body without the moment the running collection started', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, collectionRunningSince: undefined })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body whose unknown item names are not strings', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, unknownItemNames: [1] })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body whose failed avatar names are not strings', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, failedAvatarNames: [null] })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body without the round trips', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, roundTrips: undefined })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a round trip whose quantity is not a number', () => {
    const reading = () =>
      adminStatusFrom({
        ...adminStatusBody,
        roundTrips: [{ avatar: 'Alrik', item: 'Federn', quantity: '100' }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([0, -5])('refuses a round trip of %d pieces', (quantity) => {
    const reading = () =>
      adminStatusFrom({
        ...adminStatusBody,
        roundTrips: [{ avatar: 'Alrik', item: 'Federn', quantity }],
      })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a body without the round-trip abstentions', () => {
    const reading = () =>
      adminStatusFrom({ ...adminStatusBody, roundTripAbstentions: undefined })

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a round-trip abstention without an item', () => {
    const reading = () =>
      adminStatusFrom({
        ...adminStatusBody,
        roundTripAbstentions: [{ avatar: 'Zwerg', item: null }],
      })

    expect(reading).toThrow(MalformedResponse)
  })
})

const keptCollectionBody = {
  startedAt: '2026-01-02T04:00:00Z',
  kind: 'DAILY',
  endedAt: '2026-01-02T04:05:00Z',
  outcome: 'SUCCEEDED',
  failedSteps: [],
  bankAdded: 1,
  storageAdded: 0,
}

describe('the collections of the admin status wire shape', () => {
  it('reads the collections in the order the service answers them, a running one with no end and no count', () => {
    const status = adminStatusFrom({
      ...adminStatusBody,
      collections: [
        {
          ...keptCollectionBody,
          kind: 'BY_HAND',
          endedAt: null,
          outcome: 'RUNNING',
          bankAdded: null,
          storageAdded: null,
        },
        {
          ...keptCollectionBody,
          startedAt: '2026-01-01T04:00:00Z',
          outcome: 'FAILED',
          failedSteps: ['PROTOCOLS_NOT_READ', 'STOCK_NOT_READ'],
          bankAdded: 0,
        },
      ],
    })

    expect(status.collections).toStrictEqual([
      {
        startedAt: new Date('2026-01-02T04:00:00Z'),
        kind: 'BY_HAND',
        endedAt: null,
        outcome: 'RUNNING',
        failedSteps: [],
        bankAdded: null,
        storageAdded: null,
      },
      {
        startedAt: new Date('2026-01-01T04:00:00Z'),
        kind: 'DAILY',
        endedAt: new Date('2026-01-02T04:05:00Z'),
        outcome: 'FAILED',
        failedSteps: ['PROTOCOLS_NOT_READ', 'STOCK_NOT_READ'],
        bankAdded: 0,
        storageAdded: 0,
      },
    ])
  })

  it.each([
    ['no list of collections', { collections: undefined }],
    ['a list of collections that is no array', { collections: {} }],
    ['a collection that is no object', { collections: [null] }],
    ['a collection without a start', { startedAt: undefined }],
    ['a collection whose start is no instant', { startedAt: 'gestern' }],
    ['a collection without a kind', { kind: undefined }],
    ['a collection of an unknown kind', { kind: 'WEEKLY' }],
    ['a collection of a kind in small letters', { kind: 'daily' }],
    ['a collection without an end', { endedAt: undefined }],
    ['a collection whose end is no instant', { endedAt: 'später' }],
    ['a collection without an outcome', { outcome: undefined }],
    ['a collection of an unknown outcome', { outcome: 'PAUSED' }],
    ['a collection without failed steps', { failedSteps: undefined }],
    ['a collection whose failed steps are no array', { failedSteps: 'none' }],
    [
      'a collection of an unknown failed step',
      { failedSteps: ['PROTOCOLS_NOT_READ', 'COFFEE_NOT_COOKED'] },
    ],
    ['a collection without a bank count', { bankAdded: undefined }],
    ['a collection whose bank count is a text', { bankAdded: '3' }],
    ['a collection whose bank count is a fraction', { bankAdded: 1.5 }],
    ['a collection whose bank count is negative', { bankAdded: -1 }],
    ['a collection without a storage count', { storageAdded: undefined }],
    ['a collection whose storage count is a text', { storageAdded: '3' }],
    ['a collection whose storage count is negative', { storageAdded: -1 }],
  ])('refuses a body with %s', (_which, fault) => {
    const collections =
      'collections' in fault
        ? fault.collections
        : [{ ...keptCollectionBody, ...fault }]

    const reading = () => adminStatusFrom({ ...adminStatusBody, collections })

    expect(reading).toThrow(MalformedResponse)
  })
})

const accountsBody = [
  {
    name: 'Alrik',
    role: 'member',
    own: false,
    rests: false,
    lastLogin: '2026-10-20T08:15:00Z',
  },
  {
    name: 'Zwerg',
    role: 'admin',
    own: true,
    rests: true,
    lastLogin: null,
  },
]

describe('the account list wire shape', () => {
  it('reads each account with its name, its role, its own mark, its rest and its latest login', () => {
    const accounts = accountsFrom(accountsBody)

    expect(accounts).toStrictEqual([
      {
        name: 'Alrik',
        role: 'member',
        own: false,
        rests: false,
        lastLogin: new Date('2026-10-20T08:15:00Z'),
      },
      {
        name: 'Zwerg',
        role: 'admin',
        own: true,
        rests: true,
        lastLogin: null,
      },
    ])
  })

  it('reads the role and the own mark of an account', () => {
    const accounts = accountsFrom(accountsBody)

    const marks = accounts.map(({ role, own }) => ({ role, own }))

    expect(marks).toStrictEqual([
      { role: 'member', own: false },
      { role: 'admin', own: true },
    ])
  })

  it('reads the trader role of an account', () => {
    const accounts = accountsFrom([{ ...accountsBody[0], role: 'trader' }])

    const roles = accounts.map(({ role }) => role)

    expect(roles).toStrictEqual(['trader'])
  })

  it('names the three roles in the refusal of an account with any other role', () => {
    const reading = () =>
      accountsFrom([{ ...accountsBody[0], role: 'superuser' }])

    expect(reading).toThrow(
      'The API answered a role that is none of member, trader or admin',
    )
  })

  it('reads an empty list as no accounts', () => {
    const accounts = accountsFrom([])

    expect(accounts).toStrictEqual([])
  })

  it.each([
    ['an object', { items: accountsBody }],
    ['nothing', undefined],
    ['null', null],
  ])('refuses %s instead of a list', (_label, body) => {
    const reading = () => accountsFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([
    ['a name that is no string', { ...accountsBody[0], name: 7 }],
    ['no name', { ...accountsBody[0], name: undefined }],
    [
      'a role that is none of member, trader or admin',
      { ...accountsBody[0], role: 'superuser' },
    ],
    ['a role in capitals', { ...accountsBody[0], role: 'Admin' }],
    ['a role that is no string', { ...accountsBody[0], role: 7 }],
    ['no role', { ...accountsBody[0], role: undefined }],
    ['an own mark that is no boolean', { ...accountsBody[0], own: 'ja' }],
    ['no own mark', { ...accountsBody[0], own: undefined }],
    ['a rest that is no boolean', { ...accountsBody[0], rests: 'ja' }],
    ['no rest', { ...accountsBody[0], rests: undefined }],
    [
      'a login that is no instant',
      { ...accountsBody[0], lastLogin: 'gestern' },
    ],
    ['no login field at all', { ...accountsBody[0], lastLogin: undefined }],
    ['no object', 'Alrik'],
  ])('refuses an account with %s', (_label, account) => {
    const reading = () => accountsFrom([account])

    expect(reading).toThrow(MalformedResponse)
  })
})
