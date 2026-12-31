import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react'
import { StrictMode } from 'react'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'

import type { HttpGet, HttpPost, HttpPut, SessionApi } from '../api'
import {
  Forbidden,
  httpSessionApi,
  NoSuchPage,
  RequestFailed,
  Unauthorized,
} from '../api'
import type { Me } from '../domain'
import { LOAD_FAILED_MESSAGE } from '../ui'

import { App } from './App.tsx'
import overviewSortColumns from './overviewSortColumns.test.json'

const OVERVIEW_BODY = JSON.stringify({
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
    craftSubsidy: 100,
    balance: 2650,
    huntDays: 12,
    storageValue: 600,
    containsStaleSums: false,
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
      craftSubsidy: 100,
      balance: 2800,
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
      donation: 0,
      craftSubsidy: 0,
      balance: -150,
      huntDays: 0,
      lastBankActivity: null,
      lastStorageActivity: '2026-07-31T21:05:00Z',
      staleSumsFrom: null,
      active: true,
    },
  ],
})

const OVERVIEW_BODY_WITH_A_STALE_ROW = JSON.stringify({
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
    craftSubsidy: 100,
    balance: 2650,
    huntDays: 12,
    storageValue: 600,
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
      craftSubsidy: 100,
      balance: 2800,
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
      donation: 0,
      craftSubsidy: 0,
      balance: -150,
      huntDays: 0,
      lastBankActivity: '2026-08-05T09:58:00Z',
      lastStorageActivity: '2026-07-31T21:05:00Z',
      staleSumsFrom: '2026-07-30T01:12:00Z',
      active: true,
    },
  ],
})

const OVERVIEW_BODY_WHOSE_STALE_ROW_IS_OFF_THE_PAGE = JSON.stringify({
  page: 0,
  size: 1,
  totalCount: 2,
  totals: {
    bankWithdrawn: 1400,
    bankDeposited: 3450,
    storageWithdrawn: 200,
    storageDeposited: 500,
    net: 2350,
    donation: 400,
    craftSubsidy: 100,
    balance: 2650,
    huntDays: 12,
    storageValue: 600,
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
      craftSubsidy: 100,
      balance: 2800,
      huntDays: 12,
      lastBankActivity: '2026-08-04T09:30:00Z',
      lastStorageActivity: '2026-08-05T10:15:00Z',
      staleSumsFrom: null,
      active: true,
    },
  ],
})

const OVERVIEW_BODY_WITHOUT_THE_FLOWS = JSON.stringify({
  page: 0,
  size: 100,
  totalCount: 1,
  totals: {
    bankWithdrawn: 1400,
    bankDeposited: 3450,
    storageWithdrawn: 200,
    storageDeposited: 500,
    net: 2350,
    donation: null,
    craftSubsidy: null,
    balance: null,
    huntDays: 12,
    storageValue: null,
    containsStaleSums: false,
  },
  items: [
    {
      avatar: 'Calix',
      bankWithdrawn: 1200,
      bankDeposited: 3400,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2500,
      donation: null,
      craftSubsidy: null,
      balance: null,
      huntDays: 12,
      lastBankActivity: '2026-08-04T09:30:00Z',
      lastStorageActivity: '2026-08-05T10:15:00Z',
      staleSumsFrom: null,
      active: true,
    },
  ],
})

const TWO_ROWS_WITHOUT_FLOWS = JSON.stringify({
  page: 0,
  size: 100,
  totalCount: 2,
  totals: {
    bankWithdrawn: 1400,
    bankDeposited: 3450,
    storageWithdrawn: 200,
    storageDeposited: 500,
    net: 2350,
    donation: null,
    craftSubsidy: null,
    balance: null,
    huntDays: 12,
    storageValue: null,
    containsStaleSums: false,
  },
  items: [
    {
      avatar: 'Calix',
      bankWithdrawn: 1200,
      bankDeposited: 3400,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2500,
      donation: null,
      craftSubsidy: null,
      balance: null,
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
      huntDays: 0,
      lastBankActivity: null,
      lastStorageActivity: '2026-07-31T21:05:00Z',
      staleSumsFrom: null,
      active: true,
    },
  ],
})

const NO_SUMS = {
  bankWithdrawn: null,
  bankDeposited: null,
  storageWithdrawn: null,
  storageDeposited: null,
  net: null,
  donation: null,
  craftSubsidy: null,
  balance: null,
  huntDays: null,
}

const OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED = JSON.stringify({
  page: 0,
  size: 100,
  totalCount: 2,
  totals: { ...NO_SUMS, storageValue: null, containsStaleSums: true },
  items: [
    {
      avatar: 'Calix',
      bankWithdrawn: 1200,
      bankDeposited: 3400,
      storageWithdrawn: 200,
      storageDeposited: 500,
      net: 2500,
      donation: 400,
      craftSubsidy: 100,
      balance: 2800,
      huntDays: 12,
      lastBankActivity: '2026-08-04T09:30:00Z',
      lastStorageActivity: '2026-08-05T10:15:00Z',
      staleSumsFrom: '2026-07-30T01:12:00Z',
      active: true,
    },
    {
      avatar: 'Erde-Eibenlanze',
      ...NO_SUMS,
      lastBankActivity: '2026-08-05T09:58:00Z',
      lastStorageActivity: null,
      staleSumsFrom: null,
      active: true,
    },
  ],
})

const OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED_THAT_ALSO_STATES_AN_AGE =
  JSON.stringify({
    ...(JSON.parse(OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED) as object),
    totalCount: 1,
    items: [
      {
        avatar: 'Erde-Eibenlanze',
        ...NO_SUMS,
        lastBankActivity: '2026-08-05T09:58:00Z',
        lastStorageActivity: null,
        staleSumsFrom: '2026-07-30T01:12:00Z',
        active: true,
      },
    ],
  })

const NO_TOTALS = {
  bankWithdrawn: 0,
  bankDeposited: 0,
  storageWithdrawn: 0,
  storageDeposited: 0,
  net: 0,
  donation: 0,
  craftSubsidy: 0,
  balance: 0,
  huntDays: 0,
  storageValue: 0,
  containsStaleSums: false,
}

interface RosterRow {
  readonly avatar: string
  readonly active: boolean
  readonly lastStorageActivity: string | null
  readonly huntDays?: number | null
}

function rosterBodyOf(
  rows: readonly RosterRow[],
  totalCount: number = rows.length,
): string {
  return JSON.stringify({
    page: 0,
    size: 100,
    totalCount,
    totals: NO_TOTALS,
    items: rows.map((row) => ({
      huntDays: 0,
      ...row,
      lastBankActivity: null,
      bankWithdrawn: 0,
      bankDeposited: 0,
      storageWithdrawn: 0,
      storageDeposited: 0,
      net: 0,
      donation: 0,
      craftSubsidy: 0,
      balance: 0,
      staleSumsFrom: null,
    })),
  })
}

const NEWEST_ACTIVITY = '2026-08-05T10:15:00Z'

const ROSTER_MARKED_BY_THE_SERVICE = rosterBodyOf([
  { avatar: 'Aktiv', active: true, lastStorageActivity: NEWEST_ACTIVITY },
  { avatar: 'Aktivin', active: true, lastStorageActivity: null },
  { avatar: 'Ruhender', active: false, lastStorageActivity: null },
  { avatar: 'Ruhend', active: false, lastStorageActivity: null },
])

const ROSTER_MARKED_AGAINST_ITS_DATES = rosterBodyOf([
  {
    avatar: 'Letzter',
    active: true,
    lastStorageActivity: '2021-03-01T10:00:00Z',
  },
  {
    avatar: 'Weit-Zurueck',
    active: true,
    lastStorageActivity: '2020-01-01T10:00:00Z',
  },
  { avatar: 'Neu', active: false, lastStorageActivity: NEWEST_ACTIVITY },
])

const ROSTER_INTERLEAVED_BY_NAME = rosterBodyOf([
  { avatar: 'Anna', active: true, lastStorageActivity: NEWEST_ACTIVITY },
  { avatar: 'Bert', active: false, lastStorageActivity: null },
  { avatar: 'Cara', active: true, lastStorageActivity: null },
  { avatar: 'Dora', active: false, lastStorageActivity: null },
])

const ROSTER_OF_ONE_LOADED_PAGE = rosterBodyOf(
  [
    { avatar: 'Anna', active: true, lastStorageActivity: NEWEST_ACTIVITY },
    { avatar: 'Bert', active: false, lastStorageActivity: null },
  ],
  42,
)

const BANK_BODY = JSON.stringify({
  page: 0,
  size: 100,
  totalCount: 1,
  items: [
    {
      timestamp: '2026-08-05T10:15:00Z',
      avatar: 'Calix',
      amount: 500,
      transferType: 'DEPOSIT',
    },
  ],
})

const STORAGE_BODY = JSON.stringify({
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
})

const EMPTY_LEDGER_BODY = JSON.stringify({
  page: 0,
  size: 100,
  totalCount: 0,
  items: [],
})

const ADMIN_STATUS_BODY = JSON.stringify({
  lastUpdated: '2026-08-05T10:15:00Z',
  lastSuccessfulScrape: '2026-08-05T10:15:20Z',
  lastScrapeFailure: null,
  lastSuccessfulRecompute: '2026-08-05T10:15:30Z',
  lastRecomputeFailure: null,
  lastStockReadingFailure: null,
  unknownItemNames: ['Unobtainium'],
  failedAvatarNames: ['Zwerg'],
  roundTrips: [{ avatar: 'Alrik', item: 'Federn', quantity: 100 }],
  roundTripAbstentions: [{ avatar: 'Zwerg', item: 'Erz' }],
  collectionRunningSince: null,
  nextCollectionFrom: null,
  collections: [],
})

const FAILED_RUN_ADMIN_STATUS_BODY = JSON.stringify({
  lastUpdated: '2026-08-05T10:15:00Z',
  lastSuccessfulScrape: null,
  lastScrapeFailure: '2026-08-05T10:15:20Z',
  lastSuccessfulRecompute: '2026-08-05T10:15:30Z',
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

const FAILED_STOCK_READING_ADMIN_STATUS_BODY = JSON.stringify({
  lastUpdated: '2026-08-05T10:15:00Z',
  lastSuccessfulScrape: '2026-08-05T10:15:20Z',
  lastScrapeFailure: null,
  lastSuccessfulRecompute: '2026-08-05T10:15:30Z',
  lastRecomputeFailure: null,
  lastStockReadingFailure: '2026-08-04T09:40:00Z',
  unknownItemNames: [],
  failedAvatarNames: [],
  roundTrips: [],
  roundTripAbstentions: [],
  collectionRunningSince: null,
  nextCollectionFrom: null,
  collections: [],
})

const NEVER_COLLECTED_ADMIN_STATUS_BODY = JSON.stringify({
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

interface Answer {
  readonly status: number
  readonly body: string | null
}

interface FakeServer {
  readonly askedFor: string[]
  readonly posted: string[]
  readonly get: HttpGet
  readonly post: HttpPost
}

function serving(answerFor: (path: string) => Answer): FakeServer {
  const askedFor: string[] = []
  const posted: string[] = []

  return {
    askedFor,
    posted,
    get: (url) => {
      askedFor.push(url)
      const answer = answerFor(new URL(url, 'http://localhost').pathname)

      return Promise.resolve(new Response(answer.body, answer))
    },
    post: (url) => {
      posted.push(url)
      const answer = answerFor(new URL(url, 'http://localhost').pathname)

      return Promise.resolve(new Response(answer.body, answer))
    },
  }
}

function servingByUrl(answerFor: (url: string) => Answer): FakeServer {
  const askedFor: string[] = []
  const posted: string[] = []

  return {
    askedFor,
    posted,
    get: (url) => {
      askedFor.push(url)
      const answer = answerFor(url)

      return Promise.resolve(new Response(answer.body, answer))
    },
    post: (url) => {
      posted.push(url)
      const answer = answerFor(url)

      return Promise.resolve(new Response(answer.body, answer))
    },
  }
}

function alwaysServing(status: number, body: string | null): FakeServer {
  return serving(() => ({ status, body }))
}

function adminServing(statusBody: string): FakeServer {
  return serving((path) => ({
    status: 200,
    body: path === '/api/v1/admin/accounts' ? '[]' : statusBody,
  }))
}

const NO_PUT: HttpPut = () =>
  Promise.reject(new TypeError('Tests reach no network'))

const NO_SESSION: SessionApi = {
  me: () => new Promise<Me>(() => undefined),
  logOut: () => Promise.resolve(),
  changePassword: () => Promise.resolve('changed'),
  understandNotice: () => Promise.resolve(),
}

function sessionOf(me: Me, loggedOut: number[] = []): SessionApi {
  return {
    me: () => Promise.resolve(me),
    logOut: () => {
      loggedOut.push(1)

      return Promise.resolve()
    },
    changePassword: () => Promise.resolve('changed'),
    understandNotice: () => Promise.resolve(),
  }
}

function fillTheChangeOfThePassword(): void {
  fireEvent.change(screen.getByLabelText('Bisheriges Passwort'), {
    target: { value: 'Sommer-2026!' },
  })
  fireEvent.change(screen.getByLabelText('Neues Passwort'), {
    target: { value: 'Winter-2026!' },
  })
  fireEvent.change(screen.getByLabelText('Neues Passwort wiederholen'), {
    target: { value: 'Winter-2026!' },
  })
}

async function shellAt(
  address: string,
  server: FakeServer,
  navigate: (target: string) => void = () => undefined,
  session: SessionApi = NO_SESSION,
): Promise<void> {
  window.history.replaceState(null, '', address)
  render(
    <App
      get={server.get}
      post={server.post}
      put={NO_PUT}
      session={session}
      navigate={navigate}
    />,
  )
  await act(async () => undefined)
}

function rowTexts(): string[] {
  return screen.getAllByTestId('data-row').map((row) => row.textContent ?? '')
}

function headerTexts(): string[] {
  return screen
    .getAllByTestId('column-label')
    .map((header) => header.textContent ?? '')
}

function headerTextsIn(roster: string): string[] {
  return within(screen.getByTestId(roster))
    .getAllByTestId('column-label')
    .map((header) => header.textContent ?? '')
}

function rowNamesIn(roster: string): string[] {
  return within(screen.getByTestId(roster))
    .queryAllByTestId('cell-avatar')
    .map((cell) => cell.textContent ?? '')
}

function sortButtonIn(roster: string, name: RegExp): HTMLElement {
  return within(screen.getByTestId(roster)).getByRole('button', { name })
}

function statusIn(roster: string): string {
  return (
    within(screen.getByTestId(roster)).getByTestId('status-panel')
      .textContent ?? ''
  )
}

function totalRowsIn(roster: string): number {
  return within(screen.getByTestId(roster)).queryAllByTestId('total-row').length
}

function captionOf(roster: string): string {
  return (
    within(screen.getByTestId(roster))
      .getByRole('table')
      .querySelector('caption')?.textContent ?? ''
  )
}

function statTexts(): string[] {
  return Array.from(screen.getByTestId('stat-header').children).map(
    (stat) => stat.textContent ?? '',
  )
}

function statTonesOf(): (string | undefined)[] {
  return Array.from(screen.getByTestId('stat-header').children).map(
    (stat) => stat.querySelector('dd')?.dataset.tone,
  )
}

function tonesOf(columnKey: string): (string | undefined)[] {
  return screen
    .getAllByTestId(`cell-${columnKey}`)
    .map((cell) => cell.dataset.tone)
}

function shownIn(cells: readonly HTMLElement[]): readonly CellShown[] {
  return cells.map((cell) => ({
    text: cell.lastChild?.textContent ?? '',
    note: within(cell).queryByRole('note')?.textContent ?? null,
  }))
}

interface CellShown {
  readonly text: string
  readonly note: string | null
}

function overviewCounting(
  huntDaysOfTheRows: readonly (number | null)[],
  huntDaysOfTheGuild: number | null,
  served = OVERVIEW_BODY,
): string {
  const body = JSON.parse(served) as {
    readonly items: readonly object[]
    readonly totals: object
  }
  return JSON.stringify({
    ...body,
    totals: { ...body.totals, huntDays: huntDaysOfTheGuild },
    items: body.items.map((item, index) => ({
      ...item,
      huntDays: huntDaysOfTheRows[index],
    })),
  })
}

function shownStatus(): string {
  return screen.getByTestId('status-panel').textContent ?? ''
}

describe('App', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it('names the application', async () => {
    await shellAt(`/`, alwaysServing(200, OVERVIEW_BODY))

    expect(screen.getByTestId('page-brand').textContent).toBe(
      'Evergore Protocol Collector',
    )
  })

  it('shows the overview at the address the shell is served from', async () => {
    await shellAt(`/`, alwaysServing(200, OVERVIEW_BODY))

    const rows = rowTexts()

    expect(rows).toStrictEqual([
      'Calix3.4001.2005002002.5001205.08.2026 12:1504.08.2026 11:30',
      'Erde-Eibenlanze5020000-150031.07.2026 23:05–',
    ])
  })

  it('marks the row whose sums the last collection did not refresh', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_STALE_ROW),
    )

    const staleFlags = screen
      .getAllByTestId('data-row')
      .map((row) => row.dataset.stale)

    expect(staleFlags).toStrictEqual([undefined, 'true'])
    expect(screen.getByTestId('row-mark').textContent).toContain(
      'Veraltete Zahlen. Letzte erfolgreiche Aktualisierung vom 30.07.2026 03:12.',
    )
  })

  it('says on the guild row that it contains a row with stale sums', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_STALE_ROW),
    )

    expect(screen.getByTestId('total-row').dataset.stale).toBe('true')
    expect(screen.getByTestId('total-mark').textContent).toContain(
      'Enthält mindestens eine Zeile mit veralteten Zahlen.',
    )
  })

  it('keeps showing the live activity of a marked row rather than hiding it', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_STALE_ROW),
    )

    const marked = screen.getAllByTestId('data-row')[1]?.textContent ?? ''

    expect(marked).toContain('05.08.2026 11:58')
    expect(marked).toContain('31.07.2026 23:05')
  })

  it('marks no row and no total while the collection refreshed every row', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    expect(screen.queryByTestId('row-mark')).toBeNull()
    expect(screen.queryByTestId('total-mark')).toBeNull()
    expect(screen.getByTestId('total-row').dataset.stale).toBeUndefined()
  })

  it('marks no row and no guild row as not yet computed while only the guild share is unknown', async () => {
    await shellAt(`/overview`, alwaysServing(200, TWO_ROWS_WITHOUT_FLOWS))

    expect(screen.queryByTestId('row-mark')).toBeNull()
    expect(screen.queryByTestId('total-mark')).toBeNull()
    expect(screen.getByTestId('total-row').dataset.stale).toBeUndefined()
  })

  it('marks no row whose sums were computed as zero', async () => {
    const body = JSON.parse(OVERVIEW_BODY) as {
      items: Record<string, unknown>[]
    }
    body.items[0] = {
      ...body.items[0],
      bankWithdrawn: 0,
      bankDeposited: 0,
      storageWithdrawn: 0,
      storageDeposited: 0,
      net: 0,
    }
    await shellAt(`/overview`, alwaysServing(200, JSON.stringify(body)))

    expect(screen.queryByTestId('row-mark')).toBeNull()
  })

  it('says the guild contains stale sums even when that row is off the page', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WHOSE_STALE_ROW_IS_OFF_THE_PAGE),
    )

    expect(screen.queryByTestId('row-mark')).toBeNull()
    expect(screen.getByTestId('total-row').dataset.stale).toBe('true')
    expect(screen.getByTestId('total-mark').textContent).toContain(
      'Enthält mindestens eine Zeile mit veralteten Zahlen.',
    )
  })

  it('marks a row no recompute has reached as not yet computed', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const marks = screen
      .getAllByTestId('row-mark')
      .map((mark) => mark.textContent)
    const staleFlags = screen
      .getAllByTestId('data-row')
      .map((row) => row.dataset.stale)

    expect(marks).toStrictEqual([
      '!Veraltete Zahlen. Letzte erfolgreiche Aktualisierung vom 30.07.2026 03:12.',
      '!Noch nicht berechnet.',
    ])
    expect(staleFlags).toStrictEqual(['true', 'true'])
  })

  it('shows no figure in the six number columns of a row not yet computed, rather than zeros', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const numberCells = Array.from(
      screen
        .getAllByTestId('data-row')[1]
        ?.querySelectorAll('td[data-kind="number"]') ?? [],
    ).map((cell) => cell.textContent)

    expect(numberCells).toStrictEqual(['–', '–', '–', '–', '–', '–'])
  })

  it('keeps the activity of a row not yet computed beside its dashes', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const cells = Array.from(
      screen.getAllByTestId('data-row')[1]?.querySelectorAll('td') ?? [],
    ).map((cell) => cell.textContent)
    const activityCells = cells.slice(7)

    expect(activityCells).toStrictEqual(['–', '05.08.2026 11:58'])
  })

  it('shows no figure in the guild row while a member is not yet computed, rather than a total without him', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const cells = [
      'bankDeposited',
      'bankWithdrawn',
      'storageDeposited',
      'storageWithdrawn',
      'figure',
      'huntDays',
    ].map((key) => screen.queryByTestId(`total-${key}`)?.textContent)
    expect(cells).toStrictEqual(['–', '–', '–', '–', '–', '–'])
  })

  it('keeps the mark of a row not yet computed and gives its figure before the deductions no note of its own', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const row = screen.getAllByTestId('data-row')[1]
    expect(
      row === undefined
        ? null
        : within(row).getByTestId('row-mark').textContent,
    ).toBe('!Noch nicht berechnet.')
    expect(
      row === undefined ? null : within(row).queryAllByTestId('cell-mark'),
    ).toStrictEqual([])
  })

  it('gives the guild row no note before the deductions while a row is not yet computed', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.queryByTestId('total-cell-mark')).toBeNull()
  })

  it('says the guild contains a row not yet computed even when that row is off the page', async () => {
    const body = JSON.parse(OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED) as {
      items: unknown[]
      totals: Record<string, unknown>
    }
    const firstPage = {
      ...body,
      size: 1,
      items: body.items.slice(0, 1),
      totals: { ...body.totals, containsStaleSums: false },
    }
    await shellAt(`/overview`, alwaysServing(200, JSON.stringify(firstPage)))

    expect(screen.getByTestId('row-mark').textContent).toBe(
      '!Veraltete Zahlen. Letzte erfolgreiche Aktualisierung vom 30.07.2026 03:12.',
    )
    expect(screen.getByTestId('total-mark').textContent).toBe(
      '!Enthält mindestens eine Zeile, die noch nicht berechnet ist.',
    )
  })

  it('marks a row not yet computed as such even when it also states an age, because that mark wins', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(
        200,
        OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED_THAT_ALSO_STATES_AN_AGE,
      ),
    )

    expect(screen.getByTestId('row-mark').textContent).toBe(
      '!Noch nicht berechnet.',
    )
  })

  it('says on the guild row that it contains a row not yet computed, ahead of the outdated rows it also contains', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    expect(screen.getByTestId('total-row').dataset.stale).toBe('true')
    expect(screen.getByTestId('total-mark').textContent).toBe(
      '!Enthält mindestens eine Zeile, die noch nicht berechnet ist.',
    )
  })

  it('splits the roster by the mark the service gave each member', async () => {
    await shellAt(`/overview`, alwaysServing(200, ROSTER_MARKED_BY_THE_SERVICE))

    const activeNames = rowNamesIn('active-roster')
    const dormantNames = rowNamesIn('dormant-roster')

    expect([activeNames, dormantNames]).toStrictEqual([
      ['Aktiv', 'Aktivin'],
      ['Ruhender', 'Ruhend'],
    ])
  })

  it('draws no line of its own, so the mark decides whatever dates the rows carry', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, ROSTER_MARKED_AGAINST_ITS_DATES),
    )

    const activeNames = rowNamesIn('active-roster')
    const dormantNames = rowNamesIn('dormant-roster')

    expect([activeNames, dormantNames]).toStrictEqual([
      ['Letzter', 'Weit-Zurueck'],
      ['Neu'],
    ])
  })

  it('keeps the name order of the response inside each of the two tables', async () => {
    await shellAt(`/overview`, alwaysServing(200, ROSTER_INTERLEAVED_BY_NAME))

    const activeNames = rowNamesIn('active-roster')
    const dormantNames = rowNamesIn('dormant-roster')

    expect([activeNames, dormantNames]).toStrictEqual([
      ['Anna', 'Cara'],
      ['Bert', 'Dora'],
    ])
  })

  it('gives both tables the same columns', async () => {
    await shellAt(`/overview`, alwaysServing(200, ROSTER_MARKED_BY_THE_SERVICE))

    const headers = headerTextsIn('dormant-roster')

    expect(headers).toStrictEqual(headerTextsIn('active-roster'))
  })

  it('states the guild total under the active table and nowhere else', async () => {
    await shellAt(`/overview`, alwaysServing(200, ROSTER_MARKED_BY_THE_SERVICE))

    const activeTotals = totalRowsIn('active-roster')
    const dormantTotals = totalRowsIn('dormant-roster')

    expect([activeTotals, dormantTotals]).toStrictEqual([1, 0])
  })

  it('says so in the second table while no member is dormant', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const dormantNames = rowNamesIn('dormant-roster')
    const dormantStatus = statusIn('dormant-roster')

    expect([dormantNames, dormantStatus]).toStrictEqual([
      [],
      'Kein Avatar ruht.',
    ])
  })

  it('names the overview columns in German', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const headers = headerTextsIn('active-roster')

    expect(headers).toStrictEqual([
      'Avatar',
      'Bank-Einzahlung',
      'Bank-Auszahlung',
      'Einlagerung',
      'Entnahme',
      'Nach Abzügen',
      'Jagdtage',
      'Letzte Lageraktivität',
      'Letzte Bankaktivität',
    ])
  })

  it('states each figure under its own name, in the order the header reads', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const stats = statTexts()

    expect(stats).toStrictEqual([
      'Gildenbank2.050',
      'Gildenlagerwert600',
      'Gildenspende400',
      'Handwerkssubventionen100',
    ])
  })

  it('states the storage value in the header as the server rounded it rather than adding up its rounded parts', async () => {
    const body = JSON.parse(OVERVIEW_BODY) as {
      totals: { storageValue: number }
    }
    body.totals.storageValue = 599
    await shellAt(`/overview`, alwaysServing(200, JSON.stringify(body)))

    const stats = statTexts()

    expect(stats[1]).toBe('Gildenlagerwert599')
  })

  it('tones the bank as a credit and leaves the subsidy untoned', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    expect(screen.getByTestId('stat-bank').dataset.tone).toBe('credit')
    expect(screen.getByTestId('stat-subsidy').dataset.tone).toBe('neutral')
  })

  it('names both flows in the header rather than netting them into one number shaped like a balance', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    expect(screen.getByText('Gildenspende')).toBeTruthy()
    expect(screen.getByText('Handwerkssubventionen')).toBeTruthy()
  })

  it('says the header cannot answer yet while no recompute has produced the flows', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITHOUT_THE_FLOWS),
    )

    expect(screen.getByTestId('stat-donation').dataset.absent).toBe('true')
    expect(screen.getByTestId('stat-storage').dataset.absent).toBe('true')
  })

  it('says a figure is not computed in words a reader cannot mistake for a number', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITHOUT_THE_FLOWS),
    )

    expect(screen.getByTestId('stat-donation').textContent).toBe(
      'Noch nicht berechnet.',
    )
    expect(screen.getByTestId('stat-storage').textContent).not.toMatch(/[0-9]/)
  })

  it('leaves an absent figure untoned rather than painting it as a credit', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITHOUT_THE_FLOWS),
    )

    expect(screen.getByTestId('stat-donation').dataset.tone).toBe('neutral')
  })

  it('still states the measured bank while the flows are missing', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITHOUT_THE_FLOWS),
    )

    expect(screen.getByTestId('stat-bank').textContent).toBe('2.050')
  })

  it('switches the last column between the figure after and before the deductions', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const headers = headerTextsIn('active-roster')

    expect(headers).toStrictEqual([
      'Avatar',
      'Bank-Einzahlung',
      'Bank-Auszahlung',
      'Einlagerung',
      'Entnahme',
      'Vor Abzügen',
      'Jagdtage',
      'Letzte Lageraktivität',
      'Letzte Bankaktivität',
    ])
  })

  it('reports the picked figure back through the switch', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const balance = screen.getByLabelText('Vor Abzügen') as HTMLInputElement
    const contribution = screen.getByLabelText(
      'Nach Abzügen',
    ) as HTMLInputElement

    expect([balance.checked, contribution.checked]).toStrictEqual([true, false])
  })

  it('keeps the two options in one radio group so the keyboard can switch them', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const names = screen
      .getAllByRole('radio')
      .map((radio) => (radio as HTMLInputElement).name)

    expect(names).toStrictEqual(['figure', 'figure'])
  })

  it("states the guild's figure before the deductions in the total row as the server rounded it", async () => {
    const body = JSON.parse(OVERVIEW_BODY) as { totals: { balance: number } }
    body.totals.balance = 2649
    await shellAt(`/overview`, alwaysServing(200, JSON.stringify(body)))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.getByTestId('total-row').textContent).toContain('2.649')
  })

  it("states a row's figure before the deductions as the server rounded it rather than adding up its rounded parts", async () => {
    const body = JSON.parse(OVERVIEW_BODY) as { items: { balance: number }[] }
    const [calix] = body.items
    if (calix === undefined) {
      throw new TypeError('The fixture lost its first row')
    }
    calix.balance = 2799
    await shellAt(`/overview`, alwaysServing(200, JSON.stringify(body)))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.getByText('2.799')).toBeTruthy()
  })

  it('tones the switched column like the contribution it replaces', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const tones = tonesOf('figure')

    expect(tones).toStrictEqual(['neutral', 'debit'])
  })

  it('says why a row has no figure before the deductions instead of leaving a bare dash', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITHOUT_THE_FLOWS),
    )

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.getAllByTestId('cell-mark')[0]?.textContent).toContain(
      'Kein Saldo: für diese Zeile sind Gildenspende und Handwerkssubventionen noch nicht berechnet.',
    )
  })

  it('says it on every row that cannot answer, not only on one', async () => {
    await shellAt(`/overview`, alwaysServing(200, TWO_ROWS_WITHOUT_FLOWS))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.getAllByTestId('cell-mark')).toHaveLength(
      screen.getAllByTestId('data-row').length,
    )
  })

  it('says it on the guild row as well, which sums rows that cannot answer', async () => {
    await shellAt(`/overview`, alwaysServing(200, TWO_ROWS_WITHOUT_FLOWS))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.getByTestId('total-cell-mark').textContent).toContain(
      'Kein Saldo',
    )
  })

  it('states all four figures word for word while nothing is computed', async () => {
    await shellAt(`/overview`, alwaysServing(200, TWO_ROWS_WITHOUT_FLOWS))

    const stats = statTexts()

    expect(stats).toStrictEqual([
      'Gildenbank2.050',
      'GildenlagerwertNoch nicht berechnet.',
      'GildenspendeNoch nicht berechnet.',
      'HandwerkssubventionenNoch nicht berechnet.',
    ])
  })

  it('states all four figures as not yet computed while a member is not yet computed, the bank included', async () => {
    await shellAt(
      `/overview`,
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const stats = statTexts()

    expect(stats).toStrictEqual([
      'GildenbankNoch nicht berechnet.',
      'GildenlagerwertNoch nicht berechnet.',
      'GildenspendeNoch nicht berechnet.',
      'HandwerkssubventionenNoch nicht berechnet.',
    ])
    expect(screen.getByTestId('stat-bank').dataset.absent).toBe('true')
  })

  it('tones each of the four figures the way its meaning asks for', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const statTones = statTonesOf()

    expect(statTones).toStrictEqual(['credit', 'credit', 'credit', 'neutral'])
  })

  it('names what the switch controls, which is its only accessible name', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const legend = screen
      .getByTestId('switch-figure')
      .querySelector('legend')?.textContent

    expect(legend).toBe('Letzte Spalte')
  })

  it('offers the figure after the deductions before the one before them', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const switchLabels = screen
      .getAllByRole('radio')
      .map((radio) => radio.parentElement?.textContent)

    expect(switchLabels).toStrictEqual(['Nach Abzügen', 'Vor Abzügen'])
  })

  it('carries no hint on a row whose figure before the deductions is known', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(screen.queryByTestId('cell-mark')).toBeNull()
  })

  it("shows a row's figure before the deductions in the switched column", async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const rows = rowTexts()

    expect(rows[0]).toContain('2.800')
  })

  it('keeps the figure after the deductions while the switch stays on it', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const rows = rowTexts()

    expect(rows[0]).toContain('2.500')
  })

  it('keeps the table usable when the reader sorts the sixth column and then switches it', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(sortButtonIn('active-roster', /Nach Abzügen/))
    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const shownRows = rowTexts().join(' ')

    expect(shownRows).toContain('2.800')
  })

  it('keeps a sort on the sixth column when the switch changes what it shows', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(sortButtonIn('active-roster', /Nach Abzügen/))
    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const rows = rowTexts()

    expect(rows[0]).toContain('Erde-Eibenlanze')
  })

  it('does not widen the table when the switch changes the last column', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    const headers = headerTextsIn('active-roster')

    expect(headers).toHaveLength(9)
  })

  it('names the bank ledger columns in German', async () => {
    await shellAt(`/avatars/Calix/bank`, alwaysServing(200, BANK_BODY))

    const headers = headerTexts()

    expect(headers).toStrictEqual(['Zeitpunkt', 'Avatar', 'Betrag', 'Vorgang'])
  })

  it('names the storage ledger columns in German', async () => {
    await shellAt(`/avatars/Calix/storage`, alwaysServing(200, STORAGE_BODY))

    const headers = headerTexts()

    expect(headers).toStrictEqual([
      'Zeitpunkt',
      'Avatar',
      'Menge',
      'Gegenstand',
      'Qualität',
      'Vorgang',
    ])
  })

  it('tells what an avatar took out from what it put in, per ledger', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const bankWithdrawn = tonesOf('bankWithdrawn')
    const bankDeposited = tonesOf('bankDeposited')
    const storageWithdrawn = tonesOf('storageWithdrawn')
    const storageDeposited = tonesOf('storageDeposited')

    expect({
      bankWithdrawn,
      bankDeposited,
      storageWithdrawn,
      storageDeposited,
    }).toStrictEqual({
      bankWithdrawn: ['debit', 'debit'],
      bankDeposited: ['credit', 'credit'],
      storageWithdrawn: ['debit', 'neutral'],
      storageDeposited: ['credit', 'neutral'],
    })
  })

  it('shows the guild-wide total row the server computed', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    expect(screen.getByTestId('total-row').textContent).toBe(
      'Gilde3.4501.4005002002.35012––',
    )
  })

  it('says when an avatar never used one of the two ledgers', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const lastBankActivities = screen
      .getAllByTestId('cell-lastBankActivity')
      .map((cell) => cell.textContent)

    expect(lastBankActivities).toStrictEqual(['04.08.2026 11:30', '–'])
  })

  it('marks a negative guild value as taken from the guild', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const tones = tonesOf('figure')

    expect(tones).toStrictEqual(['neutral', 'debit'])
  })

  it('asks the overview route for its first page', async () => {
    const server = alwaysServing(200, OVERVIEW_BODY)

    await shellAt(`/overview`, server)

    expect(server.askedFor).toStrictEqual(['/api/v1/avatars?page=0&size=100'])
  })

  it('says that no avatar has been collected yet', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 0,
      totals: NO_TOTALS,
      items: [],
    })

    await shellAt(`/overview`, alwaysServing(200, body))

    const activeStatus = statusIn('active-roster')
    const dormantStatus = statusIn('dormant-roster')

    expect([activeStatus, dormantStatus]).toStrictEqual([
      'Noch kein Avatar erfasst.',
      'Kein Avatar ruht.',
    ])
  })

  it('counts each half against the whole guild, not against the loaded page', async () => {
    await shellAt(`/overview`, alwaysServing(200, ROSTER_OF_ONE_LOADED_PAGE))

    const activeCaption = captionOf('active-roster')
    const dormantCaption = captionOf('dormant-roster')

    expect([activeCaption, dormantCaption]).toStrictEqual([
      'Aktiv (30 Tage vor dem letzten Vorgang): 1 von 42 Avataren',
      'Ruhend: 1 von 42 Avataren',
    ])
  })

  it('shows the bank ledger the path names', async () => {
    await shellAt(`/avatars/Calix/bank`, alwaysServing(200, BANK_BODY))

    const rows = rowTexts()

    expect(rows).toStrictEqual(['05.08.2026 12:15Calix500Einzahlung'])
  })

  it('shows the storage ledger the path names', async () => {
    await shellAt(`/avatars/Calix/storage`, alwaysServing(200, STORAGE_BODY))

    const rows = rowTexts()

    expect(rows).toStrictEqual([
      '05.08.2026 12:15Calix3Erde-Eibenlanze7Entnahme',
    ])
  })

  it('asks the bank route of the avatar the path names', async () => {
    const server = alwaysServing(200, BANK_BODY)

    await shellAt(`/avatars/Erde%2FEibe/bank`, server)

    expect(server.askedFor).toStrictEqual([
      '/api/v1/avatars/Erde%2FEibe/bank?page=0&size=100',
    ])
  })

  it('says that a known avatar has no entries in this ledger', async () => {
    await shellAt(
      `/avatars/Calix/storage`,
      alwaysServing(200, EMPTY_LEDGER_BODY),
    )

    const status = shownStatus()

    expect(status).toBe('Für Calix ist hier kein Vorgang gespeichert.')
  })

  it('says that an avatar is unknown, which is not the same as an empty ledger', async () => {
    await shellAt(`/avatars/Nobody/storage`, alwaysServing(404, null))

    const status = shownStatus()

    expect(status).toBe('Kein Avatar mit dem Namen Nobody.')
  })

  it('sends the browser to the login page, with the overview as the way back, when the API refuses', async () => {
    const navigated: string[] = []

    await shellAt('/overview', alwaysServing(401, null), (target) =>
      navigated.push(target),
    )

    expect(navigated).toStrictEqual(['/login?next=%2Foverview'])
  })

  it('keeps the page and the sort of a ledger in the way back to it', async () => {
    const navigated: string[] = []

    await shellAt(
      '/avatars/Calix/bank?page=2&sort=amount&direction=ascending',
      alwaysServing(401, null),
      (target) => navigated.push(target),
    )

    expect(navigated).toStrictEqual([
      '/login?next=%2Favatars%2FCalix%2Fbank%3Fpage%3D2%26sort%3Damount%26direction%3Dascending',
    ])
  })

  it('does not go to the login page while the API answers', async () => {
    const navigated: string[] = []

    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY), (target) =>
      navigated.push(target),
    )

    expect(navigated).toStrictEqual([])
  })

  it('shows the way to the login page instead of an empty page while it goes there', async () => {
    await shellAt('/overview', alwaysServing(401, null))

    const status = shownStatus()

    expect(status).toBe('Weiter zur Anmeldung…')
  })

  it('says in German that a malformed overview body could not be loaded, not a blank page', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 0,
      items: [],
    })

    await shellAt(`/overview`, alwaysServing(200, body))

    const status = shownStatus()

    expect(status).toBe(
      'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
    )
  })

  it('says in German that the API could not be loaded, without its status', async () => {
    await shellAt(`/overview`, alwaysServing(500, null))

    const status = shownStatus()

    expect(status).toBe(
      'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
    )
  })

  it('says in German that the data could not be loaded when the request itself is rejected', async () => {
    const unreachable: HttpGet & HttpPost & HttpPut = () =>
      Promise.reject(new TypeError('Failed to fetch'))

    window.history.replaceState(null, '', `/overview`)
    render(
      <App
        get={unreachable}
        post={unreachable}
        put={unreachable}
        session={NO_SESSION}
      />,
    )
    await act(async () => undefined)

    const shown = shownStatus()
    const english = document.body.textContent.includes('Failed to fetch')

    expect({ shown, english }).toStrictEqual({
      shown:
        'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
      english: false,
    })
  })

  it('says in German that the admin status could not be loaded when it answers 400, without the status or its English', async () => {
    await shellAt('/admin', alwaysServing(400, '{"message":"Bad Request"}'))

    const shown = shownStatus()
    const status = document.body.textContent.includes('400')
    const english = document.body.textContent.includes('Bad Request')

    expect({ shown, status, english }).toStrictEqual({
      shown:
        'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
      status: false,
      english: false,
    })
  })

  it('says in German that a ledger could not be loaded when it answers 500, without the status or its English', async () => {
    await shellAt(
      `/avatars/Calix/bank`,
      alwaysServing(500, '{"message":"Internal Server Error"}'),
    )

    const shown = shownStatus()
    const status = document.body.textContent.includes('500')
    const english = document.body.textContent.includes('Internal Server Error')

    expect({ shown, status, english }).toStrictEqual({
      shown:
        'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
      status: false,
      english: false,
    })
  })

  it('sends a storage ledger the API refuses to the login page instead of calling it a failure', async () => {
    const navigated: string[] = []

    await shellAt(
      '/avatars/Calix/storage',
      alwaysServing(401, null),
      (target) => navigated.push(target),
    )

    expect(navigated).toStrictEqual([
      '/login?next=%2Favatars%2FCalix%2Fstorage',
    ])
  })

  it('is loading before the first answer arrives', () => {
    window.history.replaceState(null, '', `/overview`)
    const server = serving(() => ({ status: 200, body: OVERVIEW_BODY }))

    render(
      <App
        get={server.get}
        post={server.post}
        put={NO_PUT}
        session={NO_SESSION}
      />,
    )

    const status = shownStatus()

    expect(status).toBe('Wird geladen…')
  })

  it('shows the admin status page at its own address', async () => {
    const server = adminServing(ADMIN_STATUS_BODY)

    await shellAt('/admin', server)

    expect({
      askedFor: server.askedFor,
      unknownItemNames: screen.getByTestId('unknown-item-names').textContent,
      failedAvatarNames: screen.getByTestId('failed-avatar-names').textContent,
      roundTrips: screen.getByTestId('round-trips').textContent,
      roundTripAbstentions: screen.getByTestId('round-trip-abstentions')
        .textContent,
    }).toStrictEqual({
      askedFor: [
        '/api/v1/admin/status',
        '/api/v1/admin/accounts',
        '/api/v1/admin/usage',
      ],
      unknownItemNames: 'Unbekannte Items: Unobtainium',
      failedAvatarNames: 'Nicht aktualisierte Avatare: Zwerg',
      roundTrips: 'Verdacht auf Warenkreislauf: Alrik: 100 × Federn',
      roundTripAbstentions: 'Nicht beurteilbar (Rezept ungelesen): Zwerg: Erz',
    })
  })

  it("follows a member's name on the admin page to that member's storage ledger without leaving the shell", async () => {
    const server = serving((path) => ({
      status: 200,
      body: path.startsWith('/api/v1/avatars/')
        ? STORAGE_BODY
        : path === '/api/v1/admin/accounts'
          ? '[]'
          : ADMIN_STATUS_BODY,
    }))
    await shellAt('/admin', server)
    const name = within(screen.getByTestId('round-trips')).getByRole('link', {
      name: 'Alrik',
    })

    await act(async () => {
      fireEvent.click(name)
    })

    const lastAsked = server.askedFor.at(-1)
    expect({
      address: window.location.pathname + window.location.search,
      lastAsked,
    }).toStrictEqual({
      address: '/avatars/Alrik/storage',
      lastAsked: '/api/v1/avatars/Alrik/storage?page=0&size=100',
    })
  })

  it('shows the password of the admin who reset the own account and asks to log in at the next navigation', async () => {
    let ended = false
    const server = serving((path) => {
      if (path.endsWith('/reset')) {
        ended = true

        return { status: 200, body: '{"password":"Tannenzapfen#47"}' }
      }
      if (ended) {
        return { status: 401, body: null }
      }

      return {
        status: 200,
        body:
          path === '/api/v1/admin/accounts'
            ? '[{"name":"Alrik","role":"member","own":false,"rests":false,"lastLogin":null}]'
            : ADMIN_STATUS_BODY,
      }
    })
    const navigated: string[] = []
    await shellAt(
      '/admin',
      server,
      (target) => navigated.push(target),
      sessionOf({
        name: 'Alrik',
        canChangePassword: true,
        notice: false,
        role: 'member',
      }),
    )

    fireEvent.click(screen.getByTestId('account-reset'))
    await act(async () => {
      fireEvent.click(screen.getByTestId('reset-confirm'))
    })
    const issued = screen.getByTestId('account-issued').textContent
    const navigatedByTheReset = [...navigated]
    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Übersicht' }))
    })

    expect({ issued, navigatedByTheReset, navigated }).toStrictEqual({
      issued: 'Tannenzapfen#47',
      navigatedByTheReset: [],
      navigated: ['/login?next=%2Foverview'],
    })
  })

  it('says in German that the admin status could not be loaded, without its status', async () => {
    await shellAt('/admin', alwaysServing(500, null))

    const status = shownStatus()

    expect(status).toBe(
      'Die Daten konnten nicht geladen werden. Bitte später erneut versuchen.',
    )
  })

  it('shows the admin status page before any collection has run', async () => {
    await shellAt('/admin', adminServing(NEVER_COLLECTED_ADMIN_STATUS_BODY))

    expect({
      lastUpdated: screen.getByTestId('last-updated').textContent,
      lastSuccessfulScrape: screen.getByTestId('last-successful-scrape')
        .textContent,
      lastSuccessfulRecompute: screen.getByTestId('last-successful-recompute')
        .textContent,
      lastScrapeFailure: screen.queryByTestId('last-scrape-failure'),
      lastRecomputeFailure: screen.queryByTestId('last-recompute-failure'),
      unknownItemNames: screen.queryByTestId('unknown-item-names'),
      failedAvatarNames: screen.queryByTestId('failed-avatar-names'),
      roundTrips: screen.queryByTestId('round-trips'),
      roundTripAbstentions: screen.queryByTestId('round-trip-abstentions'),
    }).toStrictEqual({
      lastUpdated: 'Stand: noch kein Abgleich gelaufen',
      lastSuccessfulScrape: 'Letzter Scrape: noch kein Scrape gelaufen',
      lastSuccessfulRecompute:
        'Letzte Neuberechnung: noch keine Neuberechnung gelaufen',
      lastScrapeFailure: null,
      lastRecomputeFailure: null,
      unknownItemNames: null,
      failedAvatarNames: null,
      roundTrips: null,
      roundTripAbstentions: null,
    })
  })

  it('tells a failed scrape apart from the recompute that still ran', async () => {
    await shellAt('/admin', adminServing(FAILED_RUN_ADMIN_STATUS_BODY))

    expect({
      lastSuccessfulScrape: screen.getByTestId('last-successful-scrape')
        .textContent,
      lastScrapeFailure: screen.getByTestId('last-scrape-failure').textContent,
      lastSuccessfulRecompute: screen.getByTestId('last-successful-recompute')
        .textContent,
      lastRecomputeFailure: screen.queryByTestId('last-recompute-failure'),
    }).toStrictEqual({
      lastSuccessfulScrape: 'Letzter Scrape: noch kein Scrape gelaufen',
      lastScrapeFailure: 'Letzter Scrape-Fehler: 05.08.2026 12:15',
      lastSuccessfulRecompute: 'Letzte Neuberechnung: 05.08.2026 12:15',
      lastRecomputeFailure: null,
    })
  })

  it('dates a failed reading of the stock apart from the scrape and the recompute that went well', async () => {
    await shellAt(
      '/admin',
      adminServing(FAILED_STOCK_READING_ADMIN_STATUS_BODY),
    )

    expect({
      lastScrapeFailure: screen.queryByTestId('last-scrape-failure'),
      lastRecomputeFailure: screen.queryByTestId('last-recompute-failure'),
      lastStockReadingFailure: screen.getByTestId('last-stock-reading-failure')
        .textContent,
    }).toStrictEqual({
      lastScrapeFailure: null,
      lastRecomputeFailure: null,
      lastStockReadingFailure:
        'Letzter Fehler beim Lagerbestand: 04.08.2026 11:40',
    })
  })

  it('shows no failed reading of the stock beside a failed scrape', async () => {
    await shellAt('/admin', adminServing(FAILED_RUN_ADMIN_STATUS_BODY))

    const lastStockReadingFailure = screen.queryByTestId(
      'last-stock-reading-failure',
    )

    expect(lastStockReadingFailure).toBeNull()
  })

  it('has no view for a path it does not know', async () => {
    await shellAt(`/nonsense`, alwaysServing(200, OVERVIEW_BODY))

    const status = shownStatus()

    expect(status).toBe('Für /nonsense gibt es keine Ansicht.')
  })

  it('shows the view the browser moves back to in its history', async () => {
    const server = serving((path) =>
      path === '/api/v1/avatars'
        ? { status: 200, body: OVERVIEW_BODY }
        : { status: 200, body: BANK_BODY },
    )
    await shellAt(`/overview`, server)
    await act(async () => {
      fireEvent.click(screen.getAllByRole('link', { name: 'Calix' })[0])
    })

    await act(async () => {
      window.history.pushState(null, '', `/overview`)
      window.dispatchEvent(new PopStateEvent('popstate'))
    })

    expect(screen.getByTestId('view-title').textContent).toBe('Übersicht')
  })

  it('shows an avatar whose name has to be escaped in the path', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 1,
      items: [
        {
          timestamp: '2026-08-05T10:15:00Z',
          avatar: 'Öde/Grüße',
          quantity: 1,
          name: 'Magische Ätherbinde',
          quality: 100,
          transferType: 'DEPOSIT',
        },
      ],
    })
    const server = alwaysServing(200, body)

    await shellAt(`/avatars/${encodeURIComponent('Öde/Grüße')}/storage`, server)

    const rows = rowTexts()

    expect({
      askedFor: server.askedFor,
      heading: screen.getByTestId('view-title').textContent,
      rows,
    }).toStrictEqual({
      askedFor: [
        '/api/v1/avatars/%C3%96de%2FGr%C3%BC%C3%9Fe/storage?page=0&size=100',
      ],
      heading: 'Lager von Öde/Grüße',
      rows: ['05.08.2026 12:15Öde/Grüße1Magische Ätherbinde100Einlagerung'],
    })
  })

  it('shows the data once even though StrictMode mounts the shell twice', async () => {
    const server = alwaysServing(200, OVERVIEW_BODY)
    window.history.replaceState(null, '', `/overview`)

    render(
      <StrictMode>
        <App
          get={server.get}
          post={server.post}
          put={NO_PUT}
          session={NO_SESSION}
        />
      </StrictMode>,
    )
    await act(async () => undefined)

    const rows = rowTexts().length

    expect({
      rows,
      tables: screen.getAllByRole('table').length,
    }).toStrictEqual({ rows: 2, tables: 2 })
  })

  it('counts the entries of the window against the whole ledger', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 340,
      items: [
        {
          timestamp: '2026-08-05T10:15:00Z',
          avatar: 'Calix',
          amount: 500,
          transferType: 'DEPOSIT',
        },
      ],
    })

    await shellAt(`/avatars/Calix/bank`, alwaysServing(200, body))

    expect(
      screen.queryByRole('table', { name: '1 von 340 Einträgen' }),
    ).not.toBeNull()
  })

  it('offers the next page when more entries follow, but no way back on the first page', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 340,
      items: [
        {
          timestamp: '2026-08-05T10:15:00Z',
          avatar: 'Calix',
          amount: 500,
          transferType: 'DEPOSIT',
        },
      ],
    })

    await shellAt(`/avatars/Calix/bank`, alwaysServing(200, body))

    const next = screen.getByTestId('pagination-next').getAttribute('href')

    expect({
      previous: screen.queryByTestId('pagination-previous'),
      next,
    }).toStrictEqual({
      previous: null,
      next: '/avatars/Calix/bank?page=1',
    })
  })

  it('offers no next page once the last page is reached', async () => {
    const body = JSON.stringify({
      page: 3,
      size: 100,
      totalCount: 340,
      items: [
        {
          timestamp: '2026-08-05T10:15:00Z',
          avatar: 'Calix',
          amount: 500,
          transferType: 'DEPOSIT',
        },
      ],
    })

    await shellAt(`/avatars/Calix/bank?page=3`, alwaysServing(200, body))

    const previous = screen
      .getByTestId('pagination-previous')
      .getAttribute('href')

    expect({
      previous,
      next: screen.queryByTestId('pagination-next'),
    }).toStrictEqual({
      previous: '/avatars/Calix/bank?page=2',
      next: null,
    })
  })

  it('offers no next page when the last page exactly fills the count', async () => {
    const body = JSON.stringify({
      page: 3,
      size: 100,
      totalCount: 400,
      items: [
        {
          timestamp: '2026-08-05T10:15:00Z',
          avatar: 'Calix',
          amount: 500,
          transferType: 'DEPOSIT',
        },
      ],
    })

    await shellAt(`/avatars/Calix/bank?page=3`, alwaysServing(200, body))

    expect(screen.queryByTestId('pagination-next')).toBeNull()
  })

  it('follows the next-page link to a bookmarkable address and re-fetches', async () => {
    const server = servingByUrl((url) => {
      const body = url.includes('page=1')
        ? JSON.stringify({
            page: 1,
            size: 100,
            totalCount: 340,
            items: [
              {
                timestamp: '2026-08-05T10:15:00Z',
                avatar: 'Calix',
                amount: 700,
                transferType: 'WITHDRAWAL',
              },
            ],
          })
        : JSON.stringify({
            page: 0,
            size: 100,
            totalCount: 340,
            items: [
              {
                timestamp: '2026-08-05T10:15:00Z',
                avatar: 'Calix',
                amount: 500,
                transferType: 'DEPOSIT',
              },
            ],
          })

      return { status: 200, body }
    })

    await shellAt(`/avatars/Calix/bank`, server)

    await act(async () => {
      fireEvent.click(screen.getByTestId('pagination-next'))
    })

    const shown = rowTexts()
    const lastAsked = server.askedFor.at(-1)

    expect({
      shown,
      address: window.location.pathname + window.location.search,
      lastAsked,
    }).toStrictEqual({
      shown: ['05.08.2026 12:15Calix700Entnahme'],
      address: '/avatars/Calix/bank?page=1',
      lastAsked: '/api/v1/avatars/Calix/bank?page=1&size=100',
    })
  })

  it('follows an avatar link to that avatar ledger without leaving the shell', async () => {
    const server = serving((path) =>
      path === '/api/v1/avatars'
        ? { status: 200, body: OVERVIEW_BODY }
        : { status: 200, body: BANK_BODY },
    )
    await shellAt(`/overview`, server)

    await act(async () => {
      fireEvent.click(screen.getAllByRole('link', { name: 'Calix' })[0])
    })

    const shown = rowTexts()
    const lastAsked = server.askedFor.at(-1)

    expect({
      shown,
      address: window.location.pathname + window.location.search,
      lastAsked,
    }).toStrictEqual({
      shown: ['05.08.2026 12:15Calix500Einzahlung'],
      address: '/avatars/Calix/bank',
      lastAsked: '/api/v1/avatars/Calix/bank?page=0&size=100',
    })
  })

  it("follows the storage link of the overview to that avatar's storage ledger", async () => {
    const server = serving((path) =>
      path === '/api/v1/avatars'
        ? { status: 200, body: OVERVIEW_BODY }
        : { status: 200, body: STORAGE_BODY },
    )
    await shellAt(`/overview`, server)

    await act(async () => {
      fireEvent.click(
        screen.getAllByRole('link', { name: '05.08.2026 12:15' })[0],
      )
    })

    const shown = rowTexts()
    const lastAsked = server.askedFor.at(-1)

    expect({
      shown,
      address: window.location.pathname + window.location.search,
      lastAsked,
    }).toStrictEqual({
      shown: ['05.08.2026 12:15Calix3Erde-Eibenlanze7Entnahme'],
      address: '/avatars/Calix/storage',
      lastAsked: '/api/v1/avatars/Calix/storage?page=0&size=100',
    })
  })

  it('marks only the ledger it shows as the current page in the navigation', async () => {
    await shellAt(`/avatars/Calix/storage`, alwaysServing(200, STORAGE_BODY))

    const marked = screen.getAllByRole('link').map((link) => ({
      name: link.textContent,
      current: link.getAttribute('aria-current'),
    }))

    expect(marked).toStrictEqual([
      { name: 'Übersicht', current: null },
      { name: 'Bestand', current: null },
      { name: 'Bank', current: null },
      { name: 'Lager', current: 'page' },
    ])
  })

  it('gets back to the overview from a ledger', async () => {
    const server = serving((path) =>
      path === '/api/v1/avatars'
        ? { status: 200, body: OVERVIEW_BODY }
        : { status: 200, body: BANK_BODY },
    )
    await shellAt(`/avatars/Calix/bank`, server)

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Übersicht' }))
    })

    const rows = rowTexts().length

    expect({
      rows,
      address: window.location.pathname + window.location.search,
    }).toStrictEqual({ rows: 2, address: '/overview' })
  })

  it('asks the bank route for the page the address names', async () => {
    const server = alwaysServing(200, BANK_BODY)

    await shellAt(`/avatars/Calix/bank?page=1`, server)

    expect(server.askedFor).toStrictEqual([
      '/api/v1/avatars/Calix/bank?page=1&size=100',
    ])
  })

  it('asks the storage route for the sort the address names', async () => {
    const server = alwaysServing(200, STORAGE_BODY)

    await shellAt(
      `/avatars/Calix/storage?page=1&sort=quantity&direction=descending`,
      server,
    )

    expect(server.askedFor).toStrictEqual([
      '/api/v1/avatars/Calix/storage?page=1&size=100&sort=quantity&direction=descending',
    ])
  })

  it('says in German that a ledger cannot be sorted the way its address names', async () => {
    const server = alwaysServing(400, '{"message":"Bad Request"}')

    await shellAt(
      `/avatars/Calix/storage?sort=Menge&direction=descending`,
      server,
    )

    const shown = shownStatus()

    expect({
      shown,
      askedFor: server.askedFor,
    }).toStrictEqual({
      shown: 'Diese Seite gibt es nicht.',
      askedFor: [
        '/api/v1/avatars/Calix/storage?page=0&size=100&sort=Menge&direction=descending',
      ],
    })
  })

  it('says in German that a bank ledger cannot be sorted the way its address names', async () => {
    const server = alwaysServing(400, '{"message":"Bad Request"}')

    await shellAt(
      `/avatars/Calix/bank?sort=Betrag&direction=descending`,
      server,
    )

    const shown = shownStatus()

    expect({
      shown,
      askedFor: server.askedFor,
    }).toStrictEqual({
      shown: 'Diese Seite gibt es nicht.',
      askedFor: [
        '/api/v1/avatars/Calix/bank?page=0&size=100&sort=Betrag&direction=descending',
      ],
    })
  })

  it('asks the API for the whole ledger sorted when a column is chosen', async () => {
    const server = alwaysServing(200, STORAGE_BODY)
    await shellAt(`/avatars/Calix/storage`, server)

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Menge/ }))
    })

    const lastAsked = server.askedFor.at(-1)

    expect({
      address: window.location.pathname + window.location.search,
      lastAsked,
    }).toStrictEqual({
      address: '/avatars/Calix/storage?sort=quantity&direction=ascending',
      lastAsked:
        '/api/v1/avatars/Calix/storage?page=0&size=100&sort=quantity&direction=ascending',
    })
  })

  it('starts a newly chosen sort on the first page', async () => {
    const thirdPage = JSON.stringify({
      ...(JSON.parse(STORAGE_BODY) as object),
      page: 2,
      totalCount: 340,
    })
    await shellAt(
      `/avatars/Calix/storage?page=2`,
      alwaysServing(200, thirdPage),
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Gegenstand/ }))
    })

    expect(window.location.search).toBe('?sort=name&direction=ascending')
  })

  it('asks for the other direction when the sorted column is chosen again', async () => {
    await shellAt(
      `/avatars/Calix/storage?sort=quantity&direction=ascending`,
      alwaysServing(200, STORAGE_BODY),
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Menge/ }))
    })

    expect(window.location.search).toBe('?sort=quantity&direction=descending')
  })

  it('asks the bank route for the sort the address names and again for a chosen one', async () => {
    const server = alwaysServing(200, BANK_BODY)
    await shellAt(
      `/avatars/Calix/bank?sort=amount&direction=descending`,
      server,
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })

    expect(server.askedFor).toStrictEqual([
      '/api/v1/avatars/Calix/bank?page=0&size=100&sort=amount&direction=descending',
      '/api/v1/avatars/Calix/bank?page=0&size=100&sort=amount&direction=ascending',
    ])
  })

  it.each([
    ['bank', 'Zeitpunkt', 'timestamp', BANK_BODY],
    ['bank', 'Avatar', 'avatar', BANK_BODY],
    ['bank', 'Betrag', 'amount', BANK_BODY],
    ['bank', 'Vorgang', 'transferType', BANK_BODY],
    ['storage', 'Zeitpunkt', 'timestamp', STORAGE_BODY],
    ['storage', 'Avatar', 'avatar', STORAGE_BODY],
    ['storage', 'Menge', 'quantity', STORAGE_BODY],
    ['storage', 'Gegenstand', 'name', STORAGE_BODY],
    ['storage', 'Qualität', 'quality', STORAGE_BODY],
    ['storage', 'Vorgang', 'transferType', STORAGE_BODY],
  ])(
    'asks the %s ledger for its column when %s is chosen, by the wire name %s',
    async (ledger, header, wireName, body) => {
      const server = alwaysServing(200, body)
      await shellAt(`/avatars/Calix/${ledger}`, server)

      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: header }))
      })

      const lastRequest = server.askedFor.at(-1)

      expect(lastRequest).toContain(`&sort=${wireName}&`)
    },
  )

  it('marks the column the address sorts the bank ledger by', async () => {
    await shellAt(
      `/avatars/Calix/bank?sort=amount&direction=ascending`,
      alwaysServing(200, BANK_BODY),
    )

    const marks = screen
      .getAllByRole('columnheader')
      .map((header) => header.getAttribute('aria-sort'))

    expect(marks).toStrictEqual(['none', 'none', 'ascending', 'none'])
  })

  it('reverses the sort of the bank ledger when its column is chosen again', async () => {
    await shellAt(
      `/avatars/Calix/bank?sort=amount&direction=ascending`,
      alwaysServing(200, BANK_BODY),
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })

    expect(window.location.search).toBe('?sort=amount&direction=descending')
  })

  it('keeps the sort of the bank ledger in the link to the next page', async () => {
    const body = JSON.stringify({
      ...(JSON.parse(BANK_BODY) as object),
      totalCount: 340,
    })

    await shellAt(
      `/avatars/Calix/bank?sort=amount&direction=ascending`,
      alwaysServing(200, body),
    )

    const nextHref = screen.getByTestId('pagination-next').getAttribute('href')

    expect(nextHref).toBe(
      '/avatars/Calix/bank?page=1&sort=amount&direction=ascending',
    )
  })

  it('marks no column when the address names a direction the table does not know', async () => {
    await shellAt(
      `/avatars/Calix/storage?sort=quantity&direction=up`,
      alwaysServing(200, STORAGE_BODY),
    )

    const marks = screen
      .getAllByRole('columnheader')
      .map((header) => header.getAttribute('aria-sort'))

    expect(marks).toStrictEqual(Array<string>(6).fill('none'))
  })

  it('links the bank and the storage ledger without the sort of the sorted address', async () => {
    await shellAt(
      `/avatars/Calix/storage?sort=quantity&direction=descending`,
      alwaysServing(200, STORAGE_BODY),
    )

    const ledgers = ['Bank', 'Lager'].map((name) =>
      screen.getByRole('link', { name }).getAttribute('href'),
    )

    expect(ledgers).toStrictEqual([
      '/avatars/Calix/bank',
      '/avatars/Calix/storage',
    ])
  })

  it('completes an address that names only its column with the descending direction, in the request and in the mark', async () => {
    const server = alwaysServing(200, BANK_BODY)

    await shellAt(`/avatars/Calix/bank?sort=amount`, server)

    const marks = screen
      .getAllByRole('columnheader')
      .map((header) => header.getAttribute('aria-sort'))

    expect({ askedFor: server.askedFor, marks }).toStrictEqual({
      askedFor: [
        '/api/v1/avatars/Calix/bank?page=0&size=100&sort=amount&direction=descending',
      ],
      marks: ['none', 'none', 'descending', 'none'],
    })
  })

  it('marks the column the address sorts the ledger by', async () => {
    await shellAt(
      `/avatars/Calix/storage?sort=quantity&direction=descending`,
      alwaysServing(200, STORAGE_BODY),
    )

    const marks = screen
      .getAllByRole('columnheader')
      .map((header) => header.getAttribute('aria-sort'))

    expect(marks).toStrictEqual([
      'none',
      'none',
      'descending',
      'none',
      'none',
      'none',
    ])
  })

  it('shows the rows in the order the API sorted them rather than sorting them again', async () => {
    const body = JSON.stringify({
      page: 0,
      size: 100,
      totalCount: 2,
      items: ['Stahlbarren', 'Stahl-Rüstung'].map((name) => ({
        timestamp: '2026-08-05T10:15:00Z',
        avatar: 'Calix',
        quantity: 1,
        name,
        quality: 7,
        transferType: 'DEPOSIT',
      })),
    })

    await shellAt(
      `/avatars/Calix/storage?sort=name&direction=descending`,
      alwaysServing(200, body),
    )
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Gegenstand/ }))
    })

    const names = screen
      .getAllByTestId('cell-name')
      .map((cell) => cell.textContent)

    expect(names).toStrictEqual(['Stahlbarren', 'Stahl-Rüstung'])
  })

  it('keeps the sort in the links to the next and the previous page', async () => {
    const body = JSON.stringify({
      page: 1,
      size: 100,
      totalCount: 340,
      items: [],
    })

    await shellAt(
      `/avatars/Calix/storage?page=1&sort=quantity&direction=descending`,
      alwaysServing(200, body),
    )

    const previous = screen
      .getByTestId('pagination-previous')
      .getAttribute('href')
    const next = screen.getByTestId('pagination-next').getAttribute('href')

    expect({ previous, next }).toStrictEqual({
      previous: '/avatars/Calix/storage?sort=quantity&direction=descending',
      next: '/avatars/Calix/storage?page=2&sort=quantity&direction=descending',
    })
  })

  it('renders the empty state for a page past the end, not an error', async () => {
    await shellAt(
      `/avatars/Calix/bank?page=50`,
      alwaysServing(200, EMPTY_LEDGER_BODY),
    )

    const status = shownStatus()

    expect(status).toBe('Für Calix ist hier kein Vorgang gespeichert.')
  })

  it('says in German that an unclamped invalid page does not exist', async () => {
    const body = '{"message":"page: must be at least 0"}'
    const server = alwaysServing(400, body)

    await shellAt(`/avatars/Calix/bank?page=-1`, server)

    const shown = shownStatus()

    expect({
      shown,
      askedFor: server.askedFor,
    }).toStrictEqual({
      shown: 'Diese Seite gibt es nicht.',
      askedFor: ['/api/v1/avatars/Calix/bank?page=-1&size=100'],
    })
  })

  it('says in German that a storage ledger page does not exist', async () => {
    const body = '{"message":"page: must be at least 0"}'

    await shellAt(`/avatars/Calix/storage?page=-1`, alwaysServing(400, body))

    const status = shownStatus()

    expect(status).toBe('Diese Seite gibt es nicht.')
  })

  it('passes a blank page value through to the API unchanged, not defaulted', async () => {
    const server = alwaysServing(400, '{"message":"page: must not be null"}')

    await shellAt(`/avatars/Calix/bank?page=`, server)

    expect(server.askedFor).toStrictEqual([
      '/api/v1/avatars/Calix/bank?page=NaN&size=100',
    ])
  })

  it('passes a page written as a word through to the API as no number and says the page does not exist', async () => {
    const server = alwaysServing(400, '{"message":"Bad Request"}')

    await shellAt(`/avatars/Calix/bank?page=zwei`, server)

    const shown = shownStatus()

    expect({
      shown,
      askedFor: server.askedFor,
    }).toStrictEqual({
      shown: 'Diese Seite gibt es nicht.',
      askedFor: ['/api/v1/avatars/Calix/bank?page=NaN&size=100'],
    })
  })

  it("links from below the guild's position to the explanation of its figures", async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    const link = screen.getByRole('link', {
      name: 'Wie entstehen diese Zahlen?',
    })

    const href = link.getAttribute('href')
    const afterThePosition =
      screen.getByTestId('stat-header').compareDocumentPosition(link) &
      Node.DOCUMENT_POSITION_FOLLOWING

    expect({ href, afterThePosition }).toStrictEqual({
      href: '/explanation',
      afterThePosition: Node.DOCUMENT_POSITION_FOLLOWING,
    })
  })

  it('opens the explanation page when the member follows its link from the overview', async () => {
    await shellAt(`/overview`, alwaysServing(200, OVERVIEW_BODY))

    fireEvent.click(
      screen.getByRole('link', { name: 'Wie entstehen diese Zahlen?' }),
    )
    await act(async () => undefined)

    expect(screen.getByTestId('view-title').textContent).toBe(
      'So entstehen eure Zahlen',
    )
  })

  it('heads the explanation page at its own address', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    expect(screen.getByTestId('view-title').textContent).toBe(
      'So entstehen eure Zahlen',
    )
  })

  it('asks the server nothing for the explanation page', async () => {
    const server = alwaysServing(200, '{}')
    await shellAt(`/explanation`, server)

    expect(server.askedFor).toStrictEqual([])
  })

  it('heads each group one level below the page and each question one level below its group', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const groups = new Set(
      screen.getAllByTestId('group-title').map((title) => title.tagName),
    )
    const questions = new Set(
      screen.getAllByTestId('question').map((question) => question.tagName),
    )

    expect({
      page: screen.getByTestId('view-title').tagName,
      groups,
      questions,
    }).toStrictEqual({
      page: 'H2',
      groups: new Set(['H3']),
      questions: new Set(['H4']),
    })
  })

  it('introduces the invented members and the market stall before the first question', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const legend = screen
      .getAllByTestId('legend-entry')
      .map((entry) => entry.textContent)

    expect(legend).toStrictEqual([
      'Mira Mitglied ist ein Mitglied wie ihr: Sie zahlt ein, lagert ein, nimmt heraus und stellt die Übersicht um.',
      'Hanna Handwerk fertigt Waren für die Gilde aus Zutaten aus dem Gildenlager.',
      'Gero Gildenhändler handelt für die Gilde: Er nimmt Waren zum Verkauf heraus und legt Gekauftes ein.',
      'Der Marktstand ist der Händler des Spiels, mit festen Preisen und endlosem Vorrat; dort kauft ihr Handwerksmaterial und Pfeile, Bolzen und Magieessenz, und dort könnt ihr feilschen.',
    ])
  })

  it('asks its questions under their groups', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const groups = screen
      .getAllByTestId('explanation-group')
      .map((group) => [
        within(group).getByTestId('group-title').textContent,
        within(group).getAllByTestId('question').length,
      ])

    expect(groups).toStrictEqual([
      ['Was zählt', 4],
      ['Eure Zahl', 2],
      ['Die Gilde', 7],
      ['Die Übersicht lesen', 5],
      ['Umstellen', 5],
      ['Aufzeichnung', 2],
    ])
  })

  it('answers a question with its rule, its worked example and why', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const answer = screen.getAllByTestId('answer')[0]
    const calculations =
      answer === undefined
        ? []
        : within(answer)
            .getAllByTestId('calculation')
            .map((line) => line.textContent)

    expect(
      answer === undefined
        ? null
        : {
            question: within(answer).getByTestId('question').textContent,
            rule: within(answer).getByTestId('rule').textContent,
            example: within(answer).getByTestId('example-intro').textContent,
            calculations,
            why: within(answer).getByTestId('why').textContent,
          },
    ).toStrictEqual({
      question: 'Was zählt Gold in der Gildenbank?',
      rule: 'Gold zählt, wie es ist: Jede Einzahlung in die Gildenbank steht voll unter „Bank-Einzahlung“, jede Auszahlung voll unter „Bank-Auszahlung“.',
      example:
        'Beispiel: Mira Mitglied zahlt 1.000 Gold ein und hebt später 200 Gold ab.',
      calculations: [
        'Mira Mitglied Bank-Einzahlung: 1.000 Gold × 100 % = 1.000 Gold',
        'Mira Mitglied Bank-Auszahlung: 200 Gold × 100 % = 200 Gold',
      ],
      why: 'Warum? Gold ist Gold: Die Gilde kann damit genau so viel kaufen wie ihr.',
    })
  })

  it('lists the points of an answer that has them as part of its rule', async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const answer = screen
      .getAllByTestId('answer')
      .find(
        (candidate) =>
          within(candidate).getByTestId('question').textContent ===
          'Was kann das Protokoll nicht zeigen?',
      )

    expect(
      answer === undefined
        ? null
        : within(within(answer).getByTestId('rule')).getAllByRole('listitem')
            .length,
    ).toBe(3)
  })

  it("offers only the overview and the stock page, not marked as current, in the explanation page's navigation", async () => {
    await shellAt(`/explanation`, alwaysServing(200, '{}'))

    const navigation = screen
      .getAllByRole('navigation')[0]
      ?.querySelectorAll('a')

    const offered = [...(navigation ?? [])].map(
      (link) =>
        `${link.textContent} ${link.getAttribute('href') ?? ''} ${link.getAttribute('aria-current') ?? 'not current'}`,
    )

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
    ])
  })

  it('offers the ledgers of the avatar it shows in its navigation', async () => {
    await shellAt(`/avatars/Calix/bank`, alwaysServing(200, BANK_BODY))

    const navigation = screen
      .getAllByRole('link')
      .map(
        (link) =>
          `${link.textContent ?? ''} ${link.getAttribute('href') ?? ''}`,
      )

    expect(navigation).toStrictEqual([
      'Übersicht /overview',
      'Bestand /stock',
      'Bank /avatars/Calix/bank',
      'Lager /avatars/Calix/storage',
    ])
  })
})

const ADMIN_LOGIN: Me = {
  name: 'Calix',
  canChangePassword: true,
  notice: false,
  role: 'admin',
}

const MEMBER_LOGIN: Me = {
  name: 'Aurora',
  canChangePassword: true,
  notice: false,
  role: 'member',
}

function frameLinks(): string[] {
  const frame = screen.getByRole('navigation', { name: 'Hauptnavigation' })

  return [...frame.querySelectorAll('a')].map(
    (link) =>
      `${link.textContent} ${link.getAttribute('href') ?? ''} ${link.getAttribute('aria-current') ?? 'not current'}`,
  )
}

describe('App admin link in the frame', () => {
  afterEach(cleanup)

  it('offers "Admin" right after the overview to a login that holds the admin role', async () => {
    await shellAt(
      '/explanation',
      alwaysServing(200, '{}'),
      undefined,
      sessionOf(ADMIN_LOGIN),
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Schwellen /thresholds not current',
      'Admin /admin not current',
    ])
  })

  it('puts "Admin" between the overview and the ledgers of the avatar on a ledger', async () => {
    await shellAt(
      '/avatars/Calix/storage',
      alwaysServing(200, STORAGE_BODY),
      undefined,
      sessionOf(ADMIN_LOGIN),
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Schwellen /thresholds not current',
      'Admin /admin not current',
      'Bank /avatars/Calix/bank not current',
      'Lager /avatars/Calix/storage page',
    ])
  })

  it('marks "Admin" as the current page on the admin page', async () => {
    await shellAt(
      '/admin',
      adminServing(NEVER_COLLECTED_ADMIN_STATUS_BODY),
      undefined,
      sessionOf(ADMIN_LOGIN),
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Schwellen /thresholds not current',
      'Admin /admin page',
    ])
  })

  it('offers no "Admin" to a login that holds the member role', async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      sessionOf(MEMBER_LOGIN),
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview page',
      'Bestand /stock not current',
    ])
  })

  it('offers no "Admin" while the login is still being read', async () => {
    await shellAt('/overview', alwaysServing(200, OVERVIEW_BODY))

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview page',
      'Bestand /stock not current',
    ])
  })

  it('offers no "Admin" where the login could not be read', async () => {
    const failing: SessionApi = {
      ...sessionOf(ADMIN_LOGIN),
      me: () => Promise.reject(new RequestFailed(500)),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      failing,
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview page',
      'Bestand /stock not current',
    ])
  })

  it('reports the admin view once when "Admin" is followed', async () => {
    const server = reportingTo(adminServing(NEVER_COLLECTED_ADMIN_STATUS_BODY))
    await shellAt('/explanation', server, undefined, sessionOf(ADMIN_LOGIN))

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Admin' }))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'explanation' }, { view: 'admin' }])
  })

  it('reports no second admin view when "Admin" is followed on the admin page', async () => {
    const server = reportingTo(adminServing(NEVER_COLLECTED_ADMIN_STATUS_BODY))
    await shellAt('/admin', server, undefined, sessionOf(ADMIN_LOGIN))

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Admin' }))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'admin' }])
  })

  it.each([
    [
      '/password',
      alwaysServing(200, '{}'),
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin not current',
      ],
    ],
    [
      '/avatars/Calix/bank',
      alwaysServing(200, BANK_BODY),
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin not current',
        'Bank /avatars/Calix/bank page',
        'Lager /avatars/Calix/storage not current',
      ],
    ],
    [
      '/gibt-es-nicht',
      alwaysServing(200, '{}'),
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin not current',
      ],
    ],
  ])(
    'offers "Admin" at %s to a login that holds the admin role',
    async (address, server, expected) => {
      await shellAt(address, server, undefined, sessionOf(ADMIN_LOGIN))

      const offered = frameLinks()

      expect(offered).toStrictEqual(expected)
    },
  )

  it('offers "Admin" once the login is read after the page content has loaded', async () => {
    let answerTheLogin: (me: Me) => void = () => undefined
    const late: SessionApi = {
      ...sessionOf(ADMIN_LOGIN),
      me: () =>
        new Promise<Me>((resolve) => {
          answerTheLogin = resolve
        }),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      late,
    )
    const before = frameLinks()

    await act(async () => {
      answerTheLogin(ADMIN_LOGIN)
    })
    const after = frameLinks()

    expect({ before, after }).toStrictEqual({
      before: ['Übersicht /overview page', 'Bestand /stock not current'],
      after: [
        'Übersicht /overview page',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin not current',
      ],
    })
  })

  it.each([
    ['a login that ended', new Unauthorized()],
    ['a refused role', new Forbidden()],
    ['a refused page', new NoSuchPage()],
  ])('offers no "Admin" where the login is read as %s', async (_, failure) => {
    const failing: SessionApi = {
      ...sessionOf(ADMIN_LOGIN),
      me: () => Promise.reject(failure),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      failing,
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview page',
      'Bestand /stock not current',
    ])
  })

  it('shows the account area and no "Admin" to a login that holds the trader role', async () => {
    const trader: Me = { ...ADMIN_LOGIN, name: 'Haendlerin', role: 'trader' }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      sessionOf(trader),
    )

    const shown = {
      account: screen.queryByTestId('logged-in-as')?.textContent,
      offered: frameLinks(),
    }

    expect(shown).toStrictEqual({
      account: 'Angemeldet als Haendlerin',
      offered: [
        'Übersicht /overview page',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
      ],
    })
  })

  it('shows the account area and no "Admin" to a login whose role the page does not know', async () => {
    const unknownRole: Me = { ...ADMIN_LOGIN, role: 'unknown' }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      sessionOf(unknownRole),
    )

    const shown = {
      account: screen.queryByTestId('logged-in-as')?.textContent,
      offered: frameLinks(),
    }

    expect(shown).toStrictEqual({
      account: 'Angemeldet als Calix',
      offered: ['Übersicht /overview page', 'Bestand /stock not current'],
    })
  })
})

describe('App account area', () => {
  afterEach(cleanup)

  it('says who is logged in', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: false,
      role: 'member',
    })

    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    expect(screen.getByTestId('logged-in-as').textContent).toBe(
      'Angemeldet als Aurora',
    )
  })

  it('offers the buttons for a login of an account', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: false,
      role: 'member',
    })

    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    const buttons = within(screen.getByTestId('account-area'))
      .getAllByRole('button')
      .map((button) => button.textContent)
    expect(buttons).toEqual(['Abmelden', 'Passwort ändern'])
  })

  it('offers no change of a password to the login of the admin key', async () => {
    const session = sessionOf({
      name: 'admin',
      canChangePassword: false,
      notice: false,
      role: 'admin',
    })

    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    const buttons = within(screen.getByTestId('account-area'))
      .getAllByRole('button')
      .map((button) => button.textContent)
    expect(buttons).toEqual(['Abmelden'])
  })

  it('shows no account area while it does not know who is logged in', async () => {
    await shellAt('/overview', alwaysServing(200, OVERVIEW_BODY))

    expect(screen.queryByTestId('account-area')).toBeNull()
  })

  it('leads to the login page when the logout finds the login ended already', async () => {
    const navigatedTo: string[] = []
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: false,
        role: 'member',
      }),
      logOut: () => Promise.reject(new Unauthorized()),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      (target) => navigatedTo.push(target),
      session,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Abmelden' }))
    await act(async () => undefined)

    expect(navigatedTo).toStrictEqual(['/login'])
  })

  it('stays on the page and tells the member when the logout fails for any other reason', async () => {
    const navigatedTo: string[] = []
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: false,
        role: 'member',
      }),
      logOut: () => Promise.reject(new Error('Failed to fetch')),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      (target) => navigatedTo.push(target),
      session,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Abmelden' }))
    await act(async () => undefined)

    const told = within(screen.getByTestId('account-area'))
      .queryAllByTestId('status-panel')
      .map((panel) => panel.textContent)
    expect({ navigatedTo, told }).toStrictEqual({
      navigatedTo: [],
      told: ['Die Abmeldung hat nicht geklappt. Bitte erneut versuchen.'],
    })
  })

  it('opens the page to change the password from Passwort ändern', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: false,
      role: 'member',
    })
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Passwort ändern' }))
    await act(async () => undefined)

    expect({
      title: screen.getByTestId('view-title').textContent,
      path: window.location.pathname,
    }).toStrictEqual({ title: 'Passwort ändern', path: '/password' })
  })

  it('leads back to the overview once the password is changed', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: false,
      role: 'member',
    })
    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )
    fillTheChangeOfThePassword()

    fireEvent.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    await act(async () => undefined)

    expect(window.location.pathname).toBe('/overview')
  })

  it('leads the login of the admin key away from the page to change the password to the overview', async () => {
    const session = sessionOf({
      name: 'admin',
      canChangePassword: false,
      notice: false,
      role: 'admin',
    })

    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    expect(window.location.pathname).toBe('/overview')
  })

  it('replaces the page to change the password in the history when it leads the login of the admin key away', async () => {
    const session = sessionOf({
      name: 'admin',
      canChangePassword: false,
      notice: false,
      role: 'admin',
    })
    const entriesBefore = window.history.length

    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )

    expect({
      path: window.location.pathname,
      entriesAdded: window.history.length - entriesBefore,
    }).toStrictEqual({ path: '/overview', entriesAdded: 0 })
  })

  it('tells the member to wait when the service throttles the change of the password', async () => {
    const session = httpSessionApi(
      () =>
        Promise.resolve(
          new Response(
            '{"name":"Aurora","canChangePassword":true,"notice":false}',
            {
              status: 200,
            },
          ),
        ),
      () => Promise.resolve(new Response(null, { status: 429 })),
    )
    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )
    fillTheChangeOfThePassword()

    fireEvent.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    await act(async () => undefined)

    const told = screen
      .queryAllByTestId('status-panel')
      .map((panel) => panel.textContent)
    expect(told).toStrictEqual(['Zu viele Versuche. Bitte warte einen Moment.'])
  })

  it('leads a login the service knows no account for to the overview with no failure text', async () => {
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: false,
        role: 'member',
      }),
      changePassword: () => Promise.resolve('no-account'),
    }
    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      () => undefined,
      session,
    )
    fillTheChangeOfThePassword()

    fireEvent.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    await act(async () => undefined)

    const failures = screen
      .queryAllByTestId('status-panel')
      .map((panel) => panel.textContent)
      .filter((text) => text === LOAD_FAILED_MESSAGE)
    expect({ path: window.location.pathname, failures }).toStrictEqual({
      path: '/overview',
      failures: [],
    })
  })

  it('sends a change of the password the service answers with an ended login to the login page', async () => {
    const navigatedTo: string[] = []
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: false,
        role: 'member',
      }),
      changePassword: () => Promise.reject(new Unauthorized()),
    }
    await shellAt(
      '/password',
      alwaysServing(200, OVERVIEW_BODY),
      (target) => navigatedTo.push(target),
      session,
    )
    fillTheChangeOfThePassword()

    fireEvent.click(screen.getByRole('button', { name: 'Passwort speichern' }))
    await act(async () => undefined)

    expect(navigatedTo).toStrictEqual(['/login?next=%2Fpassword'])
  })

  it('logs out and leads to the login page', async () => {
    const loggedOut: number[] = []
    const navigatedTo: string[] = []
    const session = sessionOf(
      {
        name: 'Aurora',
        canChangePassword: true,
        notice: false,
        role: 'member',
      },
      loggedOut,
    )
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      (target) => navigatedTo.push(target),
      session,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Abmelden' }))
    await act(async () => undefined)

    expect({ loggedOut, navigatedTo }).toStrictEqual({
      loggedOut: [1],
      navigatedTo: ['/login'],
    })
  })
})

const NOTICE_TEXT =
  'Hinweis: Die App zeichnet auf, wann ihr euch anmeldet und welche Ansichten und Optionen ihr nutzt, damit wir sehen, was die Gilde braucht. IP-Adressen zeichnet sie dabei nicht auf. Mehr dazu auf der Seite „So entstehen eure Zahlen“.'

describe('App notice about the usage records', () => {
  afterEach(cleanup)

  it('shows the notice with its words above the view while the account has not answered it', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: true,
      role: 'member',
    })

    await shellAt('/overview', alwaysServing(500, null), undefined, session)

    expect(screen.getByTestId('usage-notice-text').textContent).toBe(
      NOTICE_TEXT,
    )
  })

  it('offers the button Verstanden in the notice', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: true,
      role: 'member',
    })

    await shellAt('/overview', alwaysServing(500, null), undefined, session)

    const buttons = within(screen.getByTestId('usage-notice'))
      .getAllByRole('button')
      .map((button) => button.textContent)
    expect(buttons).toEqual(['Verstanden'])
  })

  it.each([
    '/overview',
    '/avatars/Calix/bank',
    '/avatars/Calix/storage',
    '/explanation',
    '/password',
    '/admin',
    '/gibt-es-nicht',
  ])('shows the notice on the view at %s', async (address) => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: true,
      role: 'member',
    })

    await shellAt(address, alwaysServing(500, null), undefined, session)

    expect(screen.queryByTestId('usage-notice')).not.toBeNull()
  })

  it('shows no notice to an account that has answered it', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: false,
      role: 'member',
    })

    await shellAt('/overview', alwaysServing(500, null), undefined, session)

    expect(screen.queryByTestId('usage-notice')).toBeNull()
  })

  it('shows no notice while it does not know who is logged in', async () => {
    await shellAt('/overview', alwaysServing(500, null))

    expect(screen.queryByTestId('usage-notice')).toBeNull()
  })

  it('shows no notice while the account cannot be read', async () => {
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: true,
        role: 'member',
      }),
      me: () => Promise.reject(new Error('Failed to fetch')),
    }

    await shellAt('/overview', alwaysServing(500, null), undefined, session)

    expect(screen.queryByTestId('usage-notice')).toBeNull()
  })

  it('leads in the page to the explanation page from the notice and keeps the notice standing', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: true,
      role: 'member',
    })
    await shellAt('/overview', alwaysServing(500, null), undefined, session)

    fireEvent.click(
      within(screen.getByTestId('usage-notice')).getByRole('link', {
        name: 'So entstehen eure Zahlen',
      }),
    )
    await act(async () => undefined)

    expect({
      title: screen.getByTestId('view-title').textContent,
      path: window.location.pathname,
      noticeStands: screen.queryByTestId('usage-notice') !== null,
    }).toStrictEqual({
      title: 'So entstehen eure Zahlen',
      path: '/explanation',
      noticeStands: true,
    })
  })

  it('hides the notice when the member answers Verstanden, on this view and on the next', async () => {
    const session = sessionOf({
      name: 'Aurora',
      canChangePassword: true,
      notice: true,
      role: 'member',
    })
    await shellAt('/explanation', alwaysServing(500, null), undefined, session)

    fireEvent.click(screen.getByRole('button', { name: 'Verstanden' }))
    await act(async () => undefined)
    const hiddenHere = screen.queryByTestId('usage-notice') === null
    fireEvent.click(screen.getByRole('link', { name: 'Übersicht' }))
    await act(async () => undefined)

    expect({
      hiddenHere,
      hiddenAfterwards: screen.queryByTestId('usage-notice') === null,
    }).toStrictEqual({ hiddenHere: true, hiddenAfterwards: true })
  })

  it('sends the answer to the service once when the member answers Verstanden', async () => {
    const answered: number[] = []
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: true,
        role: 'member',
      }),
      understandNotice: () => {
        answered.push(1)

        return Promise.resolve()
      },
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      session,
    )

    fireEvent.click(screen.getByRole('button', { name: 'Verstanden' }))
    await act(async () => undefined)

    expect(answered).toStrictEqual([1])
  })

  it.each([
    ['a login that has ended', () => Promise.reject(new Unauthorized())],
    ['a refusal', () => Promise.reject(new RequestFailed(403))],
    ['a failure of the service', () => Promise.reject(new RequestFailed(500))],
    [
      'no answer from the network',
      () => Promise.reject(new Error('Failed to fetch')),
    ],
    ['no answer yet', () => new Promise<void>(() => undefined)],
  ])(
    'hides the notice and tells nothing whatever the service answers: %s',
    async (_, understandNotice) => {
      const navigatedTo: string[] = []
      const session: SessionApi = {
        ...sessionOf({
          name: 'Aurora',
          canChangePassword: true,
          notice: true,
          role: 'member',
        }),
        understandNotice,
      }
      await shellAt(
        '/overview',
        alwaysServing(200, OVERVIEW_BODY),
        (target) => navigatedTo.push(target),
        session,
      )

      const toldBefore = screen
        .queryAllByTestId('status-panel')
        .map((panel) => panel.textContent)

      fireEvent.click(screen.getByRole('button', { name: 'Verstanden' }))
      await act(async () => undefined)
      const toldAfter = screen
        .queryAllByTestId('status-panel')
        .map((panel) => panel.textContent)

      expect({
        noticeStands: screen.queryByTestId('usage-notice') !== null,
        navigatedTo,
        toldAfter,
      }).toStrictEqual({
        noticeStands: false,
        navigatedTo: [],
        toldAfter: toldBefore,
      })
    },
  )

  it('stands again at the next loading of the page when the service could not keep the answer', async () => {
    const session: SessionApi = {
      ...sessionOf({
        name: 'Aurora',
        canChangePassword: true,
        notice: true,
        role: 'member',
      }),
      understandNotice: () => Promise.reject(new RequestFailed(500)),
    }
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      session,
    )
    fireEvent.click(screen.getByRole('button', { name: 'Verstanden' }))
    await act(async () => undefined)
    cleanup()

    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY),
      undefined,
      session,
    )

    expect(screen.queryByTestId('usage-notice')).not.toBeNull()
  })
})

interface ReportingServer extends FakeServer {
  readonly reported: Record<string, unknown>[]
}

function reportingTo(base: FakeServer): ReportingServer {
  const reported: Record<string, unknown>[] = []

  return {
    ...base,
    reported,
    post: (url, body) => {
      if (url === '/api/v1/usage/events') {
        reported.push(JSON.parse(body) as Record<string, unknown>)
      }

      return base.post(url, body)
    },
  }
}

function viewsReportedTo(server: ReportingServer): Record<string, unknown>[] {
  return server.reported.filter((report) => 'view' in report)
}

describe('App usage reports of the views', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it.each([
    ['/', { view: 'overview' }],
    ['/overview', { view: 'overview' }],
    ['/explanation', { view: 'explanation' }],
    ['/admin', { view: 'admin' }],
    ['/stock', { view: 'stock' }],
    ['/password', { view: 'password' }],
    ['/avatars/Calix/bank', { view: 'bank', avatar: 'Calix' }],
    ['/avatars/Calix/storage', { view: 'storage', avatar: 'Calix' }],
    ['/avatars/%C3%84rger/bank', { view: 'bank', avatar: 'Ärger' }],
    ['/gibt-es-nicht', { view: 'none' }],
  ])(
    'reports the view at %s once when the page loads at it',
    async (address, expected) => {
      const server = reportingTo(alwaysServing(500, null))

      await shellAt(address, server)

      const views = viewsReportedTo(server)

      expect(views).toStrictEqual([expected])
    },
  )

  it('reports each view the member comes to, and a view again when the member comes back to it', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)

    await act(async () => {
      fireEvent.click(
        screen.getByRole('link', { name: 'Wie entstehen diese Zahlen?' }),
      )
    })
    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Übersicht' }))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([
      { view: 'overview' },
      { view: 'explanation' },
      { view: 'overview' },
    ])
  })

  it('reports the view the browser moves back to in its history', async () => {
    const server = reportingTo(
      serving((path) =>
        path === '/api/v1/avatars'
          ? { status: 200, body: OVERVIEW_BODY }
          : { status: 200, body: BANK_BODY },
      ),
    )
    await shellAt('/overview', server)
    await act(async () => {
      fireEvent.click(screen.getAllByRole('link', { name: 'Calix' })[0])
    })

    await act(async () => {
      window.history.pushState(null, '', '/overview')
      window.dispatchEvent(new PopStateEvent('popstate'))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([
      { view: 'overview' },
      { view: 'bank', avatar: 'Calix' },
      { view: 'overview' },
    ])
  })

  it('reports the bank and the storage ledger of an avatar apart, and another avatar again', async () => {
    const server = reportingTo(alwaysServing(200, BANK_BODY))
    await shellAt('/avatars/Calix/bank', server)

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Lager' }))
    })
    await act(async () => {
      window.history.pushState(null, '', '/avatars/Erde-Eibenlanze/storage')
      window.dispatchEvent(new PopStateEvent('popstate'))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([
      { view: 'bank', avatar: 'Calix' },
      { view: 'storage', avatar: 'Calix' },
      { view: 'storage', avatar: 'Erde-Eibenlanze' },
    ])
  })

  it('reports a ledger once however its page and its sort change', async () => {
    const server = reportingTo(
      servingByUrl(() => ({
        status: 200,
        body: JSON.stringify({
          ...(JSON.parse(BANK_BODY) as object),
          totalCount: 340,
        }),
      })),
    )
    await shellAt('/avatars/Calix/bank', server)

    await act(async () => {
      fireEvent.click(screen.getByTestId('pagination-next'))
    })
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'bank', avatar: 'Calix' }])
  })

  it('reports a view once even though StrictMode mounts the shell twice', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    window.history.replaceState(null, '', '/explanation')

    render(
      <StrictMode>
        <App
          get={server.get}
          post={server.post}
          put={NO_PUT}
          session={NO_SESSION}
        />
      </StrictMode>,
    )
    await act(async () => undefined)

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'explanation' }])
  })

  it('reports a view again at the next loading of the page', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)
    cleanup()

    await shellAt('/overview', server)

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'overview' }, { view: 'overview' }])
  })
})

function optionsReportedTo(server: ReportingServer): Record<string, unknown>[] {
  return server.reported.filter((report) => 'option' in report)
}

describe('App hunt days on the overview', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it("shows each member's hunt days and the guild's, a count of 0 included, none with a note", async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, overviewCounting([1200, 0], 1200)),
    )

    const members = shownIn(screen.queryAllByTestId('cell-huntDays'))
    const guild = shownIn(screen.queryAllByTestId('total-huntDays'))

    expect({ members, guild }).toStrictEqual({
      members: [
        { text: '1.200', note: null },
        { text: '0', note: null },
      ],
      guild: [{ text: '1.200', note: null }],
    })
  })

  it('shows the 0 hunt days of a guild without any as a count without a note', async () => {
    await shellAt('/overview', alwaysServing(200, overviewCounting([0, 0], 0)))

    const guild = shownIn(screen.queryAllByTestId('total-huntDays'))

    expect(guild).toStrictEqual([{ text: '0', note: null }])
  })

  it('leaves hunt days uncoloured, since a count is no gold', async () => {
    await shellAt('/overview', alwaysServing(200, OVERVIEW_BODY))

    const tones = [
      ...screen.queryAllByTestId('cell-huntDays'),
      ...screen.queryAllByTestId('total-huntDays'),
    ].map((cell) => cell.dataset.tone)

    expect(tones).toStrictEqual(['neutral', 'neutral', 'neutral'])
  })

  it("says why a member's hunt days are missing and leaves the counted member beside them without a note", async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, overviewCounting([null, 0], null)),
    )

    const members = shownIn(screen.queryAllByTestId('cell-huntDays'))

    expect(members).toStrictEqual([
      {
        text: '–',
        note: '!Für diese Zeile sind die Jagdtage noch nicht gezählt.',
      },
      { text: '0', note: null },
    ])
  })

  it("says on the guild row that at least one member's hunt days are missing", async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, overviewCounting([null, 0], null)),
    )

    const guild = shownIn(screen.queryAllByTestId('total-huntDays'))

    expect(guild).toStrictEqual([
      {
        text: '–',
        note: '!Für mindestens eine Zeile sind die Jagdtage noch nicht gezählt.',
      },
    ])
  })

  it('keeps the note on the missing hunt days of an outdated row beside the mark of the row', async () => {
    await shellAt(
      '/overview',
      alwaysServing(
        200,
        overviewCounting([12, null], null, OVERVIEW_BODY_WITH_A_STALE_ROW),
      ),
    )

    const outdated = shownIn(screen.queryAllByTestId('cell-huntDays'))[1]
    const marks = screen
      .queryAllByTestId('row-mark')
      .map((mark) => mark.textContent)

    expect({ outdated, marks }).toStrictEqual({
      outdated: {
        text: '–',
        note: '!Für diese Zeile sind die Jagdtage noch nicht gezählt.',
      },
      marks: [
        '!Veraltete Zahlen. Letzte erfolgreiche Aktualisierung vom 30.07.2026 03:12.',
      ],
    })
  })

  it('gives the missing hunt days of a row not yet computed no note, since the mark of the row says why', async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const members = shownIn(screen.queryAllByTestId('cell-huntDays'))

    expect(members[1]).toStrictEqual({ text: '–', note: null })
  })

  it('gives the missing hunt days of the guild row no note while a row is not yet computed', async () => {
    await shellAt(
      '/overview',
      alwaysServing(200, OVERVIEW_BODY_WITH_A_ROW_NOT_YET_COMPUTED),
    )

    const guild = shownIn(screen.queryAllByTestId('total-huntDays'))

    expect(guild).toStrictEqual([{ text: '–', note: null }])
  })

  it.each([
    { order: 'ascending', clicks: 1, names: ['Cara', 'Anna', 'Bert'] },
    { order: 'descending', clicks: 2, names: ['Anna', 'Cara', 'Bert'] },
  ])(
    'sorts a member whose hunt days are not counted last in $order order',
    async ({ clicks, names }) => {
      await shellAt(
        '/overview',
        alwaysServing(
          200,
          rosterBodyOf([
            {
              avatar: 'Anna',
              active: true,
              lastStorageActivity: null,
              huntDays: 10,
            },
            {
              avatar: 'Bert',
              active: true,
              lastStorageActivity: null,
              huntDays: null,
            },
            {
              avatar: 'Cara',
              active: true,
              lastStorageActivity: null,
              huntDays: 9,
            },
          ]),
        ),
      )
      const headers = within(
        screen.getByTestId('active-roster'),
      ).queryAllByRole('button', { name: /Jagdtage/ })

      Array.from({ length: clicks }).forEach(() =>
        headers.forEach((header) => fireEvent.click(header)),
      )
      const sorted = rowNamesIn('active-roster')

      expect(sorted).toStrictEqual(names)
    },
  )

  it('reports a sort by the hunt days under the key of their column', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)

    within(screen.getByTestId('active-roster'))
      .queryAllByRole('button', { name: /Jagdtage/ })
      .forEach((header) => fireEvent.click(header))
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      { option: 'overviewSort', column: 'huntDays', direction: 'ascending' },
    ])
  })
})

describe('App usage reports of the options of the overview', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it('reports each switch of the last column with the figure it switches to', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))
    fireEvent.click(screen.getByLabelText('Nach Abzügen'))
    fireEvent.click(screen.getByLabelText('Vor Abzügen'))
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      { option: 'lastColumn', figure: 'balance' },
      { option: 'lastColumn', figure: 'contribution' },
      { option: 'lastColumn', figure: 'balance' },
    ])
  })

  it('reports every sort of the active table, the same column again included', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)

    fireEvent.click(sortButtonIn('active-roster', /Einlagerung/))
    fireEvent.click(sortButtonIn('active-roster', /Einlagerung/))
    fireEvent.click(sortButtonIn('active-roster', /Bank-Einzahlung/))
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      {
        option: 'overviewSort',
        column: 'storageDeposited',
        direction: 'ascending',
      },
      {
        option: 'overviewSort',
        column: 'storageDeposited',
        direction: 'descending',
      },
      {
        option: 'overviewSort',
        column: 'bankDeposited',
        direction: 'ascending',
      },
    ])
  })

  it('reports a sort of the dormant table apart from the sort of the active one', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)
    fireEvent.click(sortButtonIn('active-roster', /Avatar/))

    fireEvent.click(sortButtonIn('dormant-roster', /Avatar/))
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      { option: 'overviewSort', column: 'avatar', direction: 'ascending' },
      { option: 'overviewSort', column: 'avatar', direction: 'ascending' },
    ])
  })

  it('reports a sort of the switched column under the key of the column', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)
    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    fireEvent.click(sortButtonIn('active-roster', /Vor Abzügen/))
    const options = optionsReportedTo(server)
    const lastOption = options.at(-1)

    expect(lastOption).toStrictEqual({
      option: 'overviewSort',
      column: 'figure',
      direction: 'ascending',
    })
  })

  it('reports a sort under every column key the service takes for the overview', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))
    await shellAt('/overview', server)

    within(screen.getByTestId('active-roster'))
      .getAllByRole('button')
      .forEach((header) => fireEvent.click(header))
    const columns = optionsReportedTo(server)
      .map((option) => option.column)
      .sort()
    const taken = [...overviewSortColumns].sort()

    expect(columns).toStrictEqual(taken)
  })

  it('reports no option for the view of the overview alone', async () => {
    const server = reportingTo(alwaysServing(200, OVERVIEW_BODY))

    await shellAt('/overview', server)
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([])
  })
})

function pagedBankServing(): ReportingServer {
  return reportingTo(
    servingByUrl((url) => ({
      status: 200,
      body: JSON.stringify({
        page: url.includes('page=1') ? 1 : 0,
        size: 100,
        totalCount: 340,
        items: [
          {
            timestamp: '2026-08-05T10:15:00Z',
            avatar: 'Calix',
            amount: 500,
            transferType: 'DEPOSIT',
          },
        ],
      }),
    })),
  )
}

describe('App usage reports of the options of a ledger', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it('reports each sort of the bank ledger with the column and the direction it sorts by', async () => {
    const server = reportingTo(alwaysServing(200, BANK_BODY))
    await shellAt('/avatars/Calix/bank', server)

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Zeitpunkt/ }))
    })
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      {
        option: 'ledgerSort',
        ledger: 'bank',
        column: 'amount',
        direction: 'ascending',
      },
      {
        option: 'ledgerSort',
        ledger: 'bank',
        column: 'amount',
        direction: 'descending',
      },
      {
        option: 'ledgerSort',
        ledger: 'bank',
        column: 'timestamp',
        direction: 'ascending',
      },
    ])
  })

  it('reports a sort of the storage ledger as one of the storage ledger', async () => {
    const server = reportingTo(alwaysServing(200, STORAGE_BODY))
    await shellAt('/avatars/Calix/storage', server)

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Menge/ }))
    })
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      {
        option: 'ledgerSort',
        ledger: 'storage',
        column: 'quantity',
        direction: 'ascending',
      },
    ])
  })

  it('reports each page turned, forward and back', async () => {
    const server = pagedBankServing()
    await shellAt('/avatars/Calix/bank', server)

    await act(async () => {
      fireEvent.click(screen.getByTestId('pagination-next'))
    })
    await act(async () => {
      fireEvent.click(screen.getByTestId('pagination-previous'))
    })
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([
      { option: 'ledgerPage', step: 'next' },
      { option: 'ledgerPage', step: 'previous' },
    ])
  })

  it('reports no option for a ledger opened at a page and a sort its address names', async () => {
    const server = pagedBankServing()

    await shellAt(
      '/avatars/Calix/bank?page=1&sort=amount&direction=descending',
      server,
    )
    const options = optionsReportedTo(server)

    expect(options).toStrictEqual([])
  })

  it('reports a sort of a ledger and no page turned for it', async () => {
    const server = pagedBankServing()
    await shellAt('/avatars/Calix/bank?page=1', server)

    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: /Betrag/ }))
    })
    const options = optionsReportedTo(server)

    const kinds = options.map((option) => option['option'])

    expect(kinds).toStrictEqual(['ledgerSort'])
  })
})

const STOCK_BODY = JSON.stringify({
  readAt: '2026-01-02T04:00:00Z',
  gildenkasse: 3000,
  holdings: [
    {
      storage: 'stadtlager',
      item: 'Eisenbarren',
      quantity: 1500,
      shown: true,
    },
  ],
})

const NO_FAILED_READING_BODY = JSON.stringify({ failedAt: null })

const NO_WARNINGS_BODY = JSON.stringify({ warnings: [] })

function stockServing(warningsBody: string = NO_WARNINGS_BODY): FakeServer {
  return serving((path) => {
    if (path === '/api/v1/stock') {
      return { status: 200, body: STOCK_BODY }
    }

    return {
      status: 200,
      body:
        path === '/api/v1/stock/warnings'
          ? warningsBody
          : NO_FAILED_READING_BODY,
    }
  })
}

describe('App stock page', () => {
  afterEach(cleanup)

  it('shows the guild stock at /stock', async () => {
    await shellAt('/stock', stockServing())

    const shown = {
      title: screen.getByTestId('view-title').textContent,
      moment: screen.getByTestId('stock-moment').textContent,
      gildenkasse: screen.getByTestId('gildenkasse').textContent,
    }

    expect(shown).toStrictEqual({
      title: 'Bestand',
      moment: 'Stand: 02.01.2026 05:00',
      gildenkasse: 'Gildenkasse: 3.000 Gold',
    })
  })

  it('asks the stock, the moment of the last failed reading and the restock warnings', async () => {
    const server = stockServing()

    await shellAt('/stock', server)

    const asked = [...server.askedFor].sort()

    expect(asked).toStrictEqual([
      '/api/v1/stock',
      '/api/v1/stock/last-failure',
      '/api/v1/stock/warnings',
    ])
  })

  it('lists the items under their threshold under "Nachkaufen" at /stock', async () => {
    await shellAt(
      '/stock',
      stockServing(
        JSON.stringify({
          warnings: [{ item: 'Eisenbarren', quantity: 1500, threshold: 2000 }],
        }),
      ),
    )

    const rows = within(screen.getByTestId('warnings'))
      .getAllByTestId('stock-row')
      .map((row) => [...row.children].map((cell) => cell.textContent))

    expect(rows).toStrictEqual([['Eisenbarren', '', '', '1.500', '2.000']])
  })

  it('reports the stock view once when the page loads at /stock', async () => {
    const server = reportingTo(stockServing())

    await shellAt('/stock', server)

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'stock' }])
  })

  it('sends the browser to the login page, with the stock page as the way back, when the API refuses', async () => {
    const navigated: string[] = []

    await shellAt('/stock', alwaysServing(401, null), (target) =>
      navigated.push(target),
    )

    expect(navigated).toStrictEqual(['/login?next=%2Fstock'])
  })

  it('offers "Bestand" right after the overview and marks it as the current page on the stock page', async () => {
    await shellAt('/stock', stockServing(), undefined, sessionOf(MEMBER_LOGIN))

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock page',
    ])
  })

  it('offers "Bestand" between the overview and the ledgers of the avatar on a ledger', async () => {
    await shellAt(
      '/avatars/Calix/storage',
      alwaysServing(200, STORAGE_BODY),
      undefined,
      sessionOf(MEMBER_LOGIN),
    )

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Bank /avatars/Calix/bank not current',
      'Lager /avatars/Calix/storage page',
    ])
  })

  it('offers "Bestand" before "Admin" to a login that holds the admin role', async () => {
    await shellAt('/stock', stockServing(), undefined, sessionOf(ADMIN_LOGIN))

    const offered = frameLinks()

    expect(offered).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock page',
      'Schwellen /thresholds not current',
      'Admin /admin not current',
    ])
  })

  it('gets to the stock page from the frame', async () => {
    await shellAt(
      '/overview',
      stockServing(),
      undefined,
      sessionOf(MEMBER_LOGIN),
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Bestand' }))
    })

    expect({
      title: screen.getByTestId('view-title').textContent,
      address: window.location.pathname,
    }).toStrictEqual({ title: 'Bestand', address: '/stock' })
  })
})

const TRADER_LOGIN: Me = {
  name: 'Boreas',
  canChangePassword: true,
  notice: false,
  role: 'trader',
}

const THRESHOLDS_BODY = JSON.stringify({
  items: [
    { item: 'Eisenbarren', threshold: 600, shown: true },
    { item: 'Kristall', threshold: null, shown: false },
  ],
})

interface PuttingServer extends ReportingServer {
  readonly put: HttpPut
  readonly putted: { readonly url: string; readonly body: string }[]
}

function thresholdsServing(
  status = 200,
  thresholdsBody: string = THRESHOLDS_BODY,
): PuttingServer {
  const putted: { readonly url: string; readonly body: string }[] = []
  const base = reportingTo(
    serving((path) => ({
      status,
      body: path === '/api/v1/thresholds' ? thresholdsBody : '{}',
    })),
  )

  return {
    ...base,
    putted,
    put: (url, body) => {
      putted.push({ url, body })

      return Promise.resolve(new Response(null, { status: 204 }))
    },
  }
}

async function thresholdsShellAt(
  address: string,
  server: PuttingServer,
  session: SessionApi,
  navigate: (target: string) => void = () => undefined,
): Promise<void> {
  window.history.replaceState(null, '', address)
  render(
    <App
      get={server.get}
      post={server.post}
      put={server.put}
      session={session}
      navigate={navigate}
    />,
  )
  await act(async () => undefined)
}

describe('App thresholds page', () => {
  beforeEach(() => {
    window.history.replaceState(null, '', '/')
  })

  afterEach(cleanup)

  it('shows the items the page offers at /thresholds', async () => {
    await thresholdsShellAt(
      '/thresholds',
      thresholdsServing(),
      sessionOf(TRADER_LOGIN),
    )

    const shown = {
      title: screen.getByTestId('view-title').textContent,
      items: screen
        .getAllByTestId('threshold-row')
        .map((row) => row.querySelector('td')?.textContent),
    }

    expect(shown).toStrictEqual({
      title: 'Schwellen',
      items: ['Eisenbarren', 'Kristall'],
    })
  })

  it('puts a threshold typed on the page to the thresholds route', async () => {
    const server = thresholdsServing()
    await thresholdsShellAt('/thresholds', server, sessionOf(TRADER_LOGIN))

    fireEvent.change(screen.getByLabelText('Schwelle von Kristall'), {
      target: { value: '1.500' },
    })
    await act(async () => {
      fireEvent.click(
        screen.getByRole('button', { name: 'Kristall speichern' }),
      )
    })

    expect(server.putted).toStrictEqual([
      {
        url: '/api/v1/thresholds',
        body: '{"item":"Kristall","threshold":1500}',
      },
    ])
  })

  it('tells a member that the page is reserved, offers no item and sends the browser nowhere', async () => {
    const navigated: string[] = []

    await thresholdsShellAt(
      '/thresholds',
      thresholdsServing(403),
      sessionOf(MEMBER_LOGIN),
      (target) => navigated.push(target),
    )

    const shown = screen.getByTestId('thresholds-page').textContent

    expect(shown).toContain(
      'Diese Seite ist den Händlern und dem Admin vorbehalten.',
    )
    expect(screen.queryAllByTestId('threshold-row')).toStrictEqual([])
    expect(navigated).toStrictEqual([])
  })

  it('sends the browser to the login page, with the page as the way back, when the API refuses', async () => {
    const navigated: string[] = []

    await thresholdsShellAt(
      '/thresholds',
      thresholdsServing(401),
      NO_SESSION,
      (target) => navigated.push(target),
    )

    expect(navigated).toStrictEqual(['/login?next=%2Fthresholds'])
  })

  it('reports the view of the page once when the page loads at /thresholds', async () => {
    const server = thresholdsServing()

    await thresholdsShellAt('/thresholds', server, sessionOf(TRADER_LOGIN))

    const views = viewsReportedTo(server)

    expect(views).toStrictEqual([{ view: 'thresholds' }])
  })

  it.each([
    [
      '/overview',
      [
        'Übersicht /overview page',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
      ],
    ],
    [
      '/stock',
      [
        'Übersicht /overview not current',
        'Bestand /stock page',
        'Schwellen /thresholds not current',
      ],
    ],
    [
      '/thresholds',
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds page',
      ],
    ],
    [
      '/explanation',
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
      ],
    ],
    [
      '/admin',
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
      ],
    ],
  ])(
    'offers "Schwellen" right after "Bestand" to a trader on %s',
    async (address, expected) => {
      await thresholdsShellAt(
        address,
        thresholdsServing(),
        sessionOf(TRADER_LOGIN),
      )

      const offered = frameLinks()

      expect(offered).toStrictEqual(expected)
    },
  )

  it.each([
    [
      '/overview',
      [
        'Übersicht /overview page',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin not current',
      ],
    ],
    [
      '/thresholds',
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds page',
        'Admin /admin not current',
      ],
    ],
    [
      '/admin',
      [
        'Übersicht /overview not current',
        'Bestand /stock not current',
        'Schwellen /thresholds not current',
        'Admin /admin page',
      ],
    ],
  ])(
    'offers "Schwellen" between "Bestand" and "Admin" to a login that holds the admin role on %s',
    async (address, expected) => {
      await thresholdsShellAt(
        address,
        thresholdsServing(),
        sessionOf(ADMIN_LOGIN),
      )

      const offered = frameLinks()

      expect(offered).toStrictEqual(expected)
    },
  )

  it.each(['/overview', '/thresholds', '/stock'])(
    'offers no "Schwellen" to a member on %s',
    async (address) => {
      await thresholdsShellAt(
        address,
        thresholdsServing(403),
        sessionOf(MEMBER_LOGIN),
      )

      const offered = frameLinks()
      const labels = offered.map((link) => link.split(' ')[0])

      expect(labels).toStrictEqual(['Übersicht', 'Bestand'])
    },
  )

  it('offers "Schwellen" between "Bestand" and the ledgers of the avatar on a ledger to a trader, and between "Admin" and them for the admin', async () => {
    await thresholdsShellAt(
      '/avatars/Calix/storage',
      thresholdsServing(),
      sessionOf(TRADER_LOGIN),
    )
    const tradersFrame = frameLinks()
    cleanup()
    await thresholdsShellAt(
      '/avatars/Calix/storage',
      thresholdsServing(),
      sessionOf(ADMIN_LOGIN),
    )
    const adminsFrame = frameLinks()

    expect(tradersFrame).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Schwellen /thresholds not current',
      'Bank /avatars/Calix/bank not current',
      'Lager /avatars/Calix/storage page',
    ])
    expect(adminsFrame).toStrictEqual([
      'Übersicht /overview not current',
      'Bestand /stock not current',
      'Schwellen /thresholds not current',
      'Admin /admin not current',
      'Bank /avatars/Calix/bank not current',
      'Lager /avatars/Calix/storage page',
    ])
  })

  it('gets to the page from the frame', async () => {
    await thresholdsShellAt(
      '/overview',
      thresholdsServing(),
      sessionOf(TRADER_LOGIN),
    )

    await act(async () => {
      fireEvent.click(screen.getByRole('link', { name: 'Schwellen' }))
    })

    expect({
      title: screen.getByTestId('view-title').textContent,
      address: window.location.pathname,
    }).toStrictEqual({ title: 'Schwellen', address: '/thresholds' })
  })
})
