import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import type { ProtocolApi } from '../api'
import { Forbidden, RequestFailed, Unauthorized } from '../api'
import type { Usage, UsageCounts, UsageWindow } from '../domain'
import { LOAD_FAILED_MESSAGE } from '../ui'

import { LoginNavigation } from './LoginRequired.tsx'
import { UsageSection } from './UsageSection.tsx'

afterEach(cleanup)

const NO_VIEWS = {
  overview: 0,
  stock: 0,
  thresholds: 0,
  bankOwn: 0,
  bankOthers: 0,
  storageOwn: 0,
  storageOthers: 0,
  explanation: 0,
  passwordChange: 0,
  admin: 0,
  noView: 0,
  beforeDeductions: 0,
  overviewSorted: 0,
  ledgerSorted: 0,
  ledgerPaged: 0,
}

const COUNTED_ONE_TO_FIFTEEN = {
  overview: 1,
  stock: 2,
  thresholds: 3,
  bankOwn: 4,
  bankOthers: 5,
  storageOwn: 6,
  storageOthers: 7,
  explanation: 8,
  passwordChange: 9,
  admin: 10,
  noView: 11,
  beforeDeductions: 12,
  overviewSorted: 13,
  ledgerSorted: 14,
  ledgerPaged: 15,
}

const NEVER_USED_AT_ALL =
  'Nie genutzt: Admin-Seite, Bank (eigene), Bank (fremde), Bestand, Erklärseite, Keine Ansicht, Lager (eigenes), Lager (fremdes), Passwort ändern, Schwellen, Übersicht, Übersicht sortiert, Vor Abzügen, Vorgänge geblättert, Vorgänge sortiert'

const NONE: UsageCounts = {
  logins: 0,
  pageLoads: 0,
  logouts: 0,
  daysUsed: 0,
  latestUse: null,
  ...NO_VIEWS,
}

const AURORA: UsageCounts = {
  logins: 3,
  pageLoads: 7,
  logouts: 1,
  daysUsed: 2,
  latestUse: new Date('2026-12-30T20:14:00Z'),
  ...NO_VIEWS,
}

const LAST_THIRTY_DAYS: UsageWindow = {
  accounts: [
    { name: 'Aurora', counts: AURORA },
    { name: 'Boreas', counts: NONE },
  ],
  guild: AURORA,
  adminKey: {
    logins: 1,
    pageLoads: 2,
    logouts: 0,
    daysUsed: 1,
    latestUse: new Date('2026-12-31T08:02:00Z'),
    ...NO_VIEWS,
  },
  ledgersOfOthers: [],
}

const USAGE: Usage = {
  lastThirtyDays: LAST_THIRTY_DAYS,
  allTheTime: LAST_THIRTY_DAYS,
  recordedSince: '2026-11-01',
  lostSinceStart: 0,
}

const ALL_THE_TIME: UsageWindow = {
  accounts: [
    { name: 'Aurora', counts: { ...AURORA, logins: 9, daysUsed: 5 } },
    { name: 'Boreas', counts: NONE },
  ],
  guild: { ...AURORA, logins: 9, daysUsed: 5 },
  adminKey: NONE,
  ledgersOfOthers: [],
}

const unused = (): Promise<never> => Promise.reject(new Error('unused'))

function apiAnswering(usage: Usage, asked: string[] = []): ProtocolApi {
  return {
    overview: unused,
    stock: unused,
    adminStatus: unused,
    adminAccounts: unused,
    adminUsage: () => {
      asked.push('usage')

      return Promise.resolve(usage)
    },
    resetPassword: unused,
    setRole: unused,
    startCollection: unused,
    stockCourse: unused,
    report: () => undefined,
    bankEntries: unused,
    storageEntries: unused,
  }
}

function apiRefusing(reason: Error): ProtocolApi {
  return { ...apiAnswering(USAGE), adminUsage: () => Promise.reject(reason) }
}

function shownMessages(): string[] {
  return textsOf(screen.queryAllByTestId('status-panel'))
}

async function usageSectionWith(api: ProtocolApi): Promise<void> {
  render(<UsageSection api={api} />)
  await act(async () => undefined)
}

function textsOf(elements: HTMLElement[]): string[] {
  return elements.map((element) => element.textContent ?? '')
}

function shownTable(): { headers: string[]; rows: string[][] } {
  const table = screen.getByTestId('usage')
  const rows = within(table).getAllByRole('row').slice(1)

  return {
    headers: textsOf(within(table).getAllByRole('columnheader')),
    rows: rows.map((row) => textsOf(within(row).getAllByRole('cell'))),
  }
}

const LOGIN_FIGURE_COLUMNS = 6

function shownLoginFigures(): { headers: string[]; rows: string[][] } {
  const { headers, rows } = shownTable()

  return {
    headers: headers.slice(0, LOGIN_FIGURE_COLUMNS),
    rows: rows.map((row) => row.slice(0, LOGIN_FIGURE_COLUMNS)),
  }
}

function selectedWindow(): string {
  const selected = screen.getByRole('radio', { checked: true })

  return selected.parentElement?.textContent ?? ''
}

describe('the usage section', () => {
  it('shows each account in the order given with its figures, then the guild and below it the admin key', async () => {
    await usageSectionWith(apiAnswering(USAGE))
    const shown = shownLoginFigures()

    expect(shown).toStrictEqual({
      headers: [
        'Name',
        'Anmeldungen',
        'Seite geladen',
        'Tage genutzt',
        'Zuletzt',
        'Abgemeldet',
      ],
      rows: [
        ['Aurora', '3', '7', '2', '30.12.2026 21:14', '1'],
        ['Boreas', '0', '0', '0', 'noch nie', '0'],
        ['Gilde', '3', '7', '2', '30.12.2026 21:14', '1'],
        ['admin', '1', '2', '1', '31.12.2026 09:02', '0'],
      ],
    })
  })

  it('follows the login figures with a column for each view and option', async () => {
    await usageSectionWith(apiAnswering(USAGE))

    const { headers } = shownTable()
    const viewHeaders = headers.slice(LOGIN_FIGURE_COLUMNS)

    expect(viewHeaders).toStrictEqual([
      'Übersicht',
      'Bestand',
      'Schwellen',
      'Bank (eigene)',
      'Bank (fremde)',
      'Lager (eigenes)',
      'Lager (fremdes)',
      'Erklärseite',
      'Passwort ändern',
      'Admin-Seite',
      'Keine Ansicht',
      'Vor Abzügen',
      'Übersicht sortiert',
      'Vorgänge sortiert',
      'Vorgänge geblättert',
    ])
  })

  it('gives each row its own count under each view and option, the guild row and the admin key row included', async () => {
    const counted: UsageWindow = {
      accounts: [
        { name: 'Aurora', counts: { ...AURORA, ...COUNTED_ONE_TO_FIFTEEN } },
        { name: 'Boreas', counts: NONE },
      ],
      guild: { ...AURORA, overview: 31, ledgerPaged: 32 },
      adminKey: { ...NONE, overview: 21, bankOthers: 22 },
      ledgersOfOthers: [],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, lastThirtyDays: counted }))

    const rows = shownTable().rows.map((row) => row.slice(LOGIN_FIGURE_COLUMNS))

    expect(rows).toStrictEqual([
      [
        '1',
        '2',
        '3',
        '4',
        '5',
        '6',
        '7',
        '8',
        '9',
        '10',
        '11',
        '12',
        '13',
        '14',
        '15',
      ],
      Array<string>(15).fill('0'),
      ['31', ...Array<string>(13).fill('0'), '32'],
      ['21', '0', '0', '0', '22', ...Array<string>(10).fill('0')],
    ])
  })

  it('shows the counts of the other window on the switch to all the time', async () => {
    const allTheTime: UsageWindow = {
      ...ALL_THE_TIME,
      accounts: [{ name: 'Aurora', counts: { ...AURORA, overview: 40 } }],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, allTheTime }))

    fireEvent.click(screen.getByLabelText('Alles'))
    const aurora = shownTable().rows[0]

    expect(aurora?.[LOGIN_FIGURE_COLUMNS]).toBe('40')
  })

  it('names below the table, in a line for each member, the ledgers of others the member opened and how often, in the order the service sent', async () => {
    const opened: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      ledgersOfOthers: [
        {
          member: 'Ärger',
          ledgers: [{ ledger: 'bank', avatar: 'Aurora', count: 1 }],
        },
        {
          member: 'Aurora',
          ledgers: [
            { ledger: 'storage', avatar: 'Ärger', count: 1 },
            { ledger: 'bank', avatar: 'Boreas', count: 1 },
            { ledger: 'storage', avatar: 'Boreas', count: 12 },
          ],
        },
      ],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, lastThirtyDays: opened }))

    const lines = textsOf(screen.getAllByTestId('usage-ledgers-line'))

    expect(lines).toStrictEqual([
      'Ärger: Bank von Aurora 1',
      'Aurora: Lager von Ärger 1, Bank von Boreas 1, Lager von Boreas 12',
    ])
  })

  it('names no line while no member opened a ledger of another', async () => {
    await usageSectionWith(apiAnswering(USAGE))

    expect(screen.queryByTestId('usage-ledgers')).toBeNull()
  })

  it('names the lines of the window chosen, the other window with none included', async () => {
    const allTheTime: UsageWindow = {
      ...ALL_THE_TIME,
      ledgersOfOthers: [
        {
          member: 'Aurora',
          ledgers: [{ ledger: 'bank', avatar: 'Boreas', count: 1 }],
        },
      ],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, allTheTime }))
    const lastThirtyDays = screen.queryAllByTestId('usage-ledgers-line')

    fireEvent.click(screen.getByLabelText('Alles'))
    const lines = textsOf(screen.getAllByTestId('usage-ledgers-line'))
    fireEvent.click(screen.getByLabelText('Letzte 30 Tage'))
    const backAgain = screen.queryAllByTestId('usage-ledgers-line')

    expect({
      lastThirtyDays: lastThirtyDays.length,
      lines,
      backAgain: backAgain.length,
    }).toStrictEqual({
      lastThirtyDays: 0,
      lines: ['Aurora: Bank von Boreas 1'],
      backAgain: 0,
    })
  })

  it('names under „Nie genutzt“ every view and option no member used, in the German order of the page and with the admin key left out', async () => {
    const nothingUsed: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      guild: NONE,
      adminKey: { ...NONE, admin: 5, overview: 4 },
    }
    await usageSectionWith(
      apiAnswering({ ...USAGE, lastThirtyDays: nothingUsed }),
    )

    const neverUsed = screen.getByTestId('usage-never-used').textContent

    expect(neverUsed).toBe(NEVER_USED_AT_ALL)
  })

  it('leaves what a member used out of „Nie genutzt“', async () => {
    const someUsed: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      guild: { ...NONE, overview: 2, beforeDeductions: 1, ledgerPaged: 7 },
    }
    await usageSectionWith(apiAnswering({ ...USAGE, lastThirtyDays: someUsed }))

    const neverUsed = screen.getByTestId('usage-never-used').textContent

    expect(neverUsed).toBe(
      'Nie genutzt: Admin-Seite, Bank (eigene), Bank (fremde), Bestand, Erklärseite, Keine Ansicht, Lager (eigenes), Lager (fremdes), Passwort ändern, Schwellen, Übersicht sortiert, Vorgänge sortiert',
    )
  })

  it('names „Schwellen“ under „Nie genutzt“ while no member opened the page and every other view and option was used', async () => {
    const everythingButTheThresholds: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      guild: { ...NONE, ...COUNTED_ONE_TO_FIFTEEN, thresholds: 0 },
    }
    await usageSectionWith(
      apiAnswering({ ...USAGE, lastThirtyDays: everythingButTheThresholds }),
    )

    const neverUsed = screen.getByTestId('usage-never-used').textContent

    expect(neverUsed).toBe('Nie genutzt: Schwellen')
  })

  it('counts the views of the page „Schwellen“ in a column of its own right after „Bestand“', async () => {
    const counted: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      accounts: [
        {
          name: 'Boreas',
          counts: { ...NONE, overview: 1, stock: 2, thresholds: 6, bankOwn: 9 },
        },
      ],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, lastThirtyDays: counted }))

    const { headers, rows } = shownTable()
    const afterBestand = headers.indexOf('Bestand') + 1
    const boreas = rows[0]

    expect(headers[afterBestand]).toBe('Schwellen')
    expect(boreas?.[afterBestand]).toBe('6')
  })

  it('names no „Nie genutzt“ while the members used every view and option', async () => {
    const everythingUsed: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      guild: { ...NONE, ...COUNTED_ONE_TO_FIFTEEN },
    }
    await usageSectionWith(
      apiAnswering({ ...USAGE, lastThirtyDays: everythingUsed }),
    )

    expect(screen.queryByTestId('usage-never-used')).toBeNull()
  })

  it('names „Nie genutzt“ over the window chosen', async () => {
    const usedOnlyOverAllTheTime: UsageWindow = {
      ...ALL_THE_TIME,
      guild: { ...NONE, ...COUNTED_ONE_TO_FIFTEEN, explanation: 0 },
    }
    await usageSectionWith(
      apiAnswering({
        ...USAGE,
        lastThirtyDays: { ...LAST_THIRTY_DAYS, guild: NONE },
        allTheTime: usedOnlyOverAllTheTime,
      }),
    )
    const recently = screen.getByTestId('usage-never-used').textContent

    fireEvent.click(screen.getByLabelText('Alles'))
    const overAllTheTime = screen.getByTestId('usage-never-used').textContent

    expect({ recently, overAllTheTime }).toStrictEqual({
      recently: NEVER_USED_AT_ALL,
      overAllTheTime: 'Nie genutzt: Erklärseite',
    })
  })

  it('keeps the order the service sent, where the browser would sort otherwise', async () => {
    const sent: UsageWindow = {
      ...LAST_THIRTY_DAYS,
      accounts: [
        { name: 'Zwerg', counts: NONE },
        { name: 'Ärger', counts: NONE },
        { name: 'Aurora', counts: NONE },
      ],
    }
    await usageSectionWith(apiAnswering({ ...USAGE, lastThirtyDays: sent }))
    const names = shownTable().rows.map((row) => row[0])

    expect(names).toStrictEqual(['Zwerg', 'Ärger', 'Aurora', 'Gilde', 'admin'])
  })

  it('shows the guild and the admin key alone while no account is listed', async () => {
    const noAccounts: UsageWindow = { ...LAST_THIRTY_DAYS, accounts: [] }
    await usageSectionWith(
      apiAnswering({ ...USAGE, lastThirtyDays: noAccounts }),
    )
    const names = shownTable().rows.map((row) => row[0])

    expect(names).toStrictEqual(['Gilde', 'admin'])
  })

  it('starts on the last 30 days and shows all the time on the switch without asking again', async () => {
    const asked: string[] = []
    await usageSectionWith(
      apiAnswering({ ...USAGE, allTheTime: ALL_THE_TIME }, asked),
    )
    const selectedFirst = selectedWindow()
    const auroraFirst = shownLoginFigures().rows[0]

    fireEvent.click(screen.getByLabelText('Alles'))
    const selectedThen = selectedWindow()
    const rowsThen = shownLoginFigures().rows

    expect({
      selectedFirst,
      auroraFirst,
      selectedThen,
      rowsThen,
      asked,
    }).toStrictEqual({
      selectedFirst: 'Letzte 30 Tage',
      auroraFirst: ['Aurora', '3', '7', '2', '30.12.2026 21:14', '1'],
      selectedThen: 'Alles',
      rowsThen: [
        ['Aurora', '9', '7', '5', '30.12.2026 21:14', '1'],
        ['Boreas', '0', '0', '0', 'noch nie', '0'],
        ['Gilde', '9', '7', '5', '30.12.2026 21:14', '1'],
        ['admin', '0', '0', '0', 'noch nie', '0'],
      ],
      asked: ['usage'],
    })
  })

  it('names the day the records start and no lost records while none are lost', async () => {
    await usageSectionWith(apiAnswering(USAGE))

    expect({
      recordedSince: screen.getByTestId('usage-recorded-since').textContent,
      lost: screen.queryByTestId('usage-lost'),
    }).toStrictEqual({
      recordedSince: 'Aufgezeichnet seit 01.11.2026',
      lost: null,
    })
  })

  it('says that nothing is recorded yet and how many records were lost since the start', async () => {
    await usageSectionWith(
      apiAnswering({ ...USAGE, recordedSince: null, lostSinceStart: 1 }),
    )

    expect({
      recordedSince: screen.getByTestId('usage-recorded-since').textContent,
      lost: screen.getByTestId('usage-lost').textContent,
    }).toStrictEqual({
      recordedSince: 'Noch keine Aufzeichnung.',
      lost: 'Seit dem Start verloren: 1',
    })
  })

  it.each([
    {
      reason: new Forbidden(),
      message: 'Diese Seite ist dem Admin vorbehalten.',
    },
    { reason: new RequestFailed(500), message: LOAD_FAILED_MESSAGE },
  ])('answers a refused or failed load with „$message“', async (refusal) => {
    await usageSectionWith(apiRefusing(refusal.reason))
    const messages = shownMessages()

    expect(messages).toStrictEqual([refusal.message])
  })

  it('sends to the login page when the login has ended', async () => {
    const navigatedTo: string[] = []
    render(
      <LoginNavigation.Provider
        value={(target) => {
          navigatedTo.push(target)
        }}
      >
        <UsageSection api={apiRefusing(new Unauthorized())} />
      </LoginNavigation.Provider>,
    )
    await act(async () => undefined)
    const pages = navigatedTo.map((target) => target.split('?')[0])

    expect(pages).toStrictEqual(['/login'])
  })
})
