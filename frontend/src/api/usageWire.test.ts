import { describe, expect, it } from 'vitest'

import { MalformedResponse } from './apiErrors.ts'
import { usageFrom } from './usageWire.ts'

const VIEW_AND_OPTION_COUNTS = [
  'overview',
  'stock',
  'thresholds',
  'bankOwn',
  'bankOthers',
  'storageOwn',
  'storageOthers',
  'explanation',
  'passwordChange',
  'admin',
  'noView',
  'beforeDeductions',
  'overviewSorted',
  'ledgerSorted',
  'ledgerPaged',
]

function noViewsOrOptions(): Record<string, number> {
  return Object.fromEntries(VIEW_AND_OPTION_COUNTS.map((field) => [field, 0]))
}

function countsBody(overrides: Record<string, unknown> = {}) {
  return {
    logins: 0,
    pageLoads: 0,
    logouts: 0,
    daysUsed: 0,
    latestUse: null,
    ...noViewsOrOptions(),
    ...overrides,
  }
}

function windowBody(overrides: Record<string, unknown> = {}) {
  return {
    accounts: [],
    guild: countsBody(),
    adminKey: countsBody(),
    ledgersOfOthers: [],
    ...overrides,
  }
}

function usageBody(overrides: Record<string, unknown> = {}) {
  return {
    lastThirtyDays: windowBody(),
    allTheTime: windowBody(),
    recordedSince: null,
    lostSinceStart: 0,
    ...overrides,
  }
}

describe('the usage wire shape', () => {
  it('reads both windows with their accounts, the guild, the admin key, the first day and the lost records', () => {
    const usage = usageFrom(
      usageBody({
        lastThirtyDays: windowBody({
          accounts: [
            {
              name: 'Aurora',
              counts: countsBody({
                logins: 3,
                pageLoads: 7,
                logouts: 2,
                daysUsed: 2,
                latestUse: '2026-01-09T20:14:00Z',
              }),
            },
            { name: 'Boreas', counts: countsBody() },
          ],
          guild: countsBody({
            logins: 3,
            pageLoads: 7,
            logouts: 2,
            daysUsed: 2,
            latestUse: '2026-01-09T20:14:00Z',
          }),
          adminKey: countsBody({
            logins: 1,
            daysUsed: 1,
            latestUse: '2026-01-10T08:02:00Z',
          }),
        }),
        allTheTime: windowBody({
          accounts: [{ name: 'Aurora', counts: countsBody({ logins: 5 }) }],
        }),
        recordedSince: '2025-11-01',
        lostSinceStart: 4,
      }),
    )

    expect(usage).toStrictEqual({
      lastThirtyDays: {
        accounts: [
          {
            name: 'Aurora',
            counts: countsBody({
              logins: 3,
              pageLoads: 7,
              logouts: 2,
              daysUsed: 2,
              latestUse: new Date('2026-01-09T20:14:00Z'),
            }),
          },
          { name: 'Boreas', counts: countsBody() },
        ],
        guild: countsBody({
          logins: 3,
          pageLoads: 7,
          logouts: 2,
          daysUsed: 2,
          latestUse: new Date('2026-01-09T20:14:00Z'),
        }),
        adminKey: countsBody({
          logins: 1,
          daysUsed: 1,
          latestUse: new Date('2026-01-10T08:02:00Z'),
        }),
        ledgersOfOthers: [],
      },
      allTheTime: {
        accounts: [{ name: 'Aurora', counts: countsBody({ logins: 5 }) }],
        guild: countsBody(),
        adminKey: countsBody(),
        ledgersOfOthers: [],
      },
      recordedSince: '2025-11-01',
      lostSinceStart: 4,
    })
  })

  it('reads a service without records as recorded since no day', () => {
    const usage = usageFrom(usageBody())

    expect(usage.recordedSince).toBeNull()
  })

  it.each(['lastThirtyDays', 'allTheTime'])(
    'refuses a body without the window %s',
    (window) => {
      const reading = () => usageFrom(usageBody({ [window]: undefined }))

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each([-1, 1.5, '3', null])(
    'refuses a count of %s, which is no whole number of at least 0',
    (count) => {
      const body = usageBody({
        lastThirtyDays: windowBody({
          accounts: [
            { name: 'Aurora', counts: countsBody({ pageLoads: count }) },
          ],
        }),
      })
      const reading = () => usageFrom(body)

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each(['logins', 'pageLoads', 'logouts', 'daysUsed'])(
    'refuses a %s of "3", which is no number',
    (field) => {
      const body = usageBody({
        lastThirtyDays: windowBody({ guild: countsBody({ [field]: '3' }) }),
      })
      const reading = () => usageFrom(body)

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it('reads each count of a view or an option under its own name', () => {
    const counted = Object.fromEntries(
      VIEW_AND_OPTION_COUNTS.map((field, position) => [field, position + 1]),
    )
    const body = usageBody({
      lastThirtyDays: windowBody({
        accounts: [{ name: 'Aurora', counts: countsBody(counted) }],
      }),
    })

    const usage = usageFrom(body)

    expect(usage.lastThirtyDays.accounts[0]?.counts).toMatchObject(counted)
  })

  it.each(VIEW_AND_OPTION_COUNTS)(
    'refuses a row without the count %s',
    (field) => {
      const body = usageBody({
        lastThirtyDays: windowBody({
          guild: countsBody({ [field]: undefined }),
        }),
      })
      const reading = () => usageFrom(body)

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each(VIEW_AND_OPTION_COUNTS)(
    'refuses the count %s when it is no whole number of at least 0',
    (field) => {
      const body = usageBody({
        allTheTime: windowBody({
          adminKey: countsBody({ [field]: -1 }),
        }),
      })
      const reading = () => usageFrom(body)

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it('reads the ledgers of others each member opened, in the window that names them', () => {
    const body = usageBody({
      lastThirtyDays: windowBody({
        ledgersOfOthers: [
          {
            member: 'Aurora',
            ledgers: [
              { ledger: 'bank', avatar: 'Boreas', count: 2 },
              { ledger: 'storage', avatar: 'Boreas', count: 1 },
            ],
          },
        ],
      }),
    })

    const usage = usageFrom(body)

    expect([
      usage.lastThirtyDays.ledgersOfOthers,
      usage.allTheTime.ledgersOfOthers,
    ]).toStrictEqual([
      [
        {
          member: 'Aurora',
          ledgers: [
            { ledger: 'bank', avatar: 'Boreas', count: 2 },
            { ledger: 'storage', avatar: 'Boreas', count: 1 },
          ],
        },
      ],
      [],
    ])
  })

  it('refuses a window without its ledgers of others', () => {
    const body = usageBody({
      allTheTime: windowBody({ ledgersOfOthers: undefined }),
    })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([
    ['without a member', { ledgers: [] }],
    ['with a member that is no name', { member: 7, ledgers: [] }],
    ['without its ledgers', { member: 'Aurora' }],
    [
      'with a ledger that is neither bank nor storage',
      {
        member: 'Aurora',
        ledgers: [{ ledger: 'guild', avatar: 'Boreas', count: 1 }],
      },
    ],
    [
      'with a ledger without an avatar',
      { member: 'Aurora', ledgers: [{ ledger: 'bank', count: 1 }] },
    ],
    [
      'with a count of 1.5',
      {
        member: 'Aurora',
        ledgers: [{ ledger: 'bank', avatar: 'Boreas', count: 1.5 }],
      },
    ],
    [
      'with a count of -1',
      {
        member: 'Aurora',
        ledgers: [{ ledger: 'bank', avatar: 'Boreas', count: -1 }],
      },
    ],
  ])('refuses a member of the ledgers of others %s', (_, member) => {
    const body = usageBody({
      lastThirtyDays: windowBody({ ledgersOfOthers: [member] }),
    })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it.each(['recordedSince', 'lostSinceStart'])(
    'refuses a body without %s',
    (field) => {
      const reading = () => usageFrom(usageBody({ [field]: undefined }))

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it.each(['guild', 'adminKey'])('refuses a window without the %s', (row) => {
    const body = usageBody({ allTheTime: windowBody({ [row]: undefined }) })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([undefined, 7])('refuses an account with the name %s', (name) => {
    const body = usageBody({
      allTheTime: windowBody({ accounts: [{ name, counts: countsBody() }] }),
    })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it.each([-1, 2.5, '4'])('refuses a count of lost records of %s', (lost) => {
    const reading = () => usageFrom(usageBody({ lostSinceStart: lost }))

    expect(reading).toThrow(MalformedResponse)
  })

  it.each(['10.01.2026', '2026-01-10T00:00:00Z', 42])(
    'refuses a first day of %s, which is no calendar day',
    (day) => {
      const reading = () => usageFrom(usageBody({ recordedSince: day }))

      expect(reading).toThrow(MalformedResponse)
    },
  )

  it('refuses an account without counts', () => {
    const body = usageBody({
      allTheTime: windowBody({ accounts: [{ name: 'Aurora' }] }),
    })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })

  it('refuses a latest use that is no instant', () => {
    const body = usageBody({
      lastThirtyDays: windowBody({
        guild: countsBody({ latestUse: 'gestern' }),
      }),
    })
    const reading = () => usageFrom(body)

    expect(reading).toThrow(MalformedResponse)
  })
})
