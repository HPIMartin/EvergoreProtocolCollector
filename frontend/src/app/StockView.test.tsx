import { act, cleanup, render, screen, within } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import type { ProtocolApi } from '../api'
import { RequestFailed } from '../api'
import type { RestockWarning, Stock, StockHolding, StockPage } from '../domain'
import { LOAD_FAILED_MESSAGE } from '../ui'

import { LoginNavigation } from './LoginRequired.tsx'
import { StockView } from './StockView.tsx'

afterEach(cleanup)

const unused = (): Promise<never> => Promise.reject(new Error('unused'))

function apiServing(read: () => Promise<StockPage>): ProtocolApi {
  return {
    overview: unused,
    stock: read,
    adminStatus: unused,
    adminAccounts: unused,
    adminUsage: unused,
    resetPassword: unused,
    setRole: unused,
    startCollection: unused,
    stockCourse: unused,
    report: () => undefined,
    bankEntries: unused,
    storageEntries: unused,
  }
}

function holding(
  item: string,
  quantity: number,
  quality: number | null = null,
  variant: string | null = null,
  category: string | null = null,
  shown = true,
): StockHolding {
  return { item, quality, variant, quantity, category, shown }
}

function stockOf(
  stadtlager: readonly StockHolding[],
  gildenlager: readonly StockHolding[],
  gildenkasse = 0,
  readAt = '2026-01-02T04:00:00Z',
): Stock {
  return { readAt: new Date(readAt), gildenkasse, stadtlager, gildenlager }
}

async function shown(
  page: Omit<StockPage, 'warnings'> & {
    readonly warnings?: readonly RestockWarning[]
  },
): Promise<void> {
  const served: StockPage = { warnings: [], ...page }
  render(
    <LoginNavigation value={() => undefined}>
      <StockView api={apiServing(() => Promise.resolve(served))} />
    </LoginNavigation>,
  )
  await act(async () => undefined)
}

function warning(
  item: string,
  quantity: number,
  threshold: number,
  quality: number | null = null,
  variant: string | null = null,
): RestockWarning {
  return { item, quality, variant, quantity, threshold }
}

function content(): string {
  return screen.getByTestId('stock-page').textContent
}

function rowsOf(storage: string): string[][] {
  return within(screen.getByTestId(storage))
    .getAllByTestId('stock-row')
    .map((row) => [...row.children].map((cell) => cell.textContent))
}

describe('StockView', () => {
  it('is headed "Bestand"', async () => {
    await shown({ stock: stockOf([], []), lastFailure: null })

    expect(screen.getByTestId('view-title').textContent).toBe('Bestand')
  })

  it('names the moment the reading started in Berlin time', async () => {
    await shown({
      stock: stockOf([], [], 0, '2026-01-02T04:00:00Z'),
      lastFailure: null,
    })

    expect(screen.getByTestId('stock-moment').textContent).toBe(
      'Stand: 02.01.2026 05:00',
    )
  })

  it('names the gold of the Gildenkasse with the German grouping', async () => {
    await shown({ stock: stockOf([], [], 3000), lastFailure: null })

    expect(screen.getByTestId('gildenkasse').textContent).toBe(
      'Gildenkasse: 3.000 Gold',
    )
  })

  it('names the gold of an empty Gildenkasse', async () => {
    await shown({ stock: stockOf([], [], 0), lastFailure: null })

    expect(screen.getByTestId('gildenkasse').textContent).toBe(
      'Gildenkasse: 0 Gold',
    )
  })

  it('heads the columns of a storage with its items', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 5)], []),
      lastFailure: null,
    })

    const headers = within(screen.getByTestId('stadtlager'))
      .getAllByRole('columnheader')
      .map((header) => header.textContent)

    expect(headers).toStrictEqual([
      'Gegenstand',
      'Qualität',
      'Variante',
      'Menge',
    ])
  })

  it('lists the items of the Stadtlager in the served order, a missing quality and variant left empty and a quantity grouped', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Eisenbarren', 1500),
          holding('Kurzschwert', 2, 100, '+1'),
          holding('Unobtainium', 4),
        ],
        [],
      ),
      lastFailure: null,
    })

    const rows = rowsOf('stadtlager')

    expect(rows).toStrictEqual([
      ['Eisenbarren', '', '', '1.500'],
      ['Kurzschwert', '100', '+1', '2'],
      ['Unobtainium', '', '', '4'],
    ])
  })

  it('lists the items of the Gildenlager apart from those of the Stadtlager', async () => {
    await shown({
      stock: stockOf(
        [holding('Eisenbarren', 5)],
        [holding('Kristall', 240), holding('Kristall-Schwert (Plan)', 2)],
      ),
      lastFailure: null,
    })

    const rows = rowsOf('gildenlager')

    expect(rows).toStrictEqual([
      ['Kristall', '', '', '240'],
      ['Kristall-Schwert (Plan)', '', '', '2'],
    ])
  })

  it('puts the Stadtlager before the Gildenlager', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 5)], [holding('Kristall', 1)]),
      lastFailure: null,
    })

    const text = content()
    const stadtlager = text.indexOf('Stadtlager')
    const gildenlager = text.indexOf('Gildenlager')

    expect(stadtlager).toBeLessThan(gildenlager)
  })

  it('says a storage holds no item where it holds none, beside the other with its items', async () => {
    await shown({
      stock: stockOf([], [holding('Kristall', 250)]),
      lastFailure: null,
    })

    const text = content()

    expect(text).toContain('Stadtlager: keine Gegenstände')
    expect(text).not.toContain('Gildenlager: keine Gegenstände')
    expect(screen.queryByTestId('stadtlager')).toBeNull()
  })

  it('says each storage holds no item where both hold none', async () => {
    await shown({ stock: stockOf([], []), lastFailure: null })

    const text = content()

    expect(text).toContain('Stadtlager: keine Gegenstände')
    expect(text).toContain('Gildenlager: keine Gegenstände')
  })

  it('shows an item name as text and never as markup', async () => {
    await shown({
      stock: stockOf([holding('<b>Axt</b>', 1)], []),
      lastFailure: null,
    })

    const rows = rowsOf('stadtlager')
    const bold = screen.getByTestId('stock-page').querySelector('b')

    expect(rows).toStrictEqual([['<b>Axt</b>', '', '', '1']])
    expect(bold).toBeNull()
  })

  it('says the stock was not read yet, and shows none, where no reading is kept', async () => {
    await shown({ stock: null, lastFailure: null })

    const text = content()

    expect(text).toContain('Der Bestand wurde noch nicht gelesen.')
    expect(text).not.toContain('Stand:')
    expect(text).not.toContain('Gildenkasse')
    expect(text).not.toContain('Stadtlager')
    expect(text).not.toContain('Gildenlager')
  })

  it('names no failed reading where none failed and no stock is kept', async () => {
    await shown({ stock: null, lastFailure: null })

    const text = content()

    expect(text).toContain('Der Bestand wurde noch nicht gelesen.')
    expect(text).not.toContain('Der Bestand konnte')
  })

  it('names the failed reading with its moment where no stock is kept', async () => {
    await shown({
      stock: null,
      lastFailure: new Date('2026-01-02T04:00:00Z'),
    })

    const text = content()

    expect(text).toContain(
      'Der Bestand konnte am 02.01.2026 05:00 nicht gelesen werden.',
    )
  })

  it('names a failed reading newer than the stock above the stock, which keeps its own moment', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 12)], [], 2500),
      lastFailure: new Date('2026-01-03T04:00:00Z'),
    })

    const text = content()
    const notice = text.indexOf(
      'Der Bestand konnte am 03.01.2026 05:00 nicht gelesen werden.',
    )
    const moment = text.indexOf('Stand: 02.01.2026 05:00')

    expect(notice).toBeGreaterThan(-1)
    expect(notice).toBeLessThan(moment)
    expect(text).not.toContain('Stand: 03.01.2026 05:00')
    expect(text).toContain('Gildenkasse: 2.500 Gold')
  })

  it.each([
    ['older than', '2026-01-02T04:00:00Z', false],
    ['at the very moment of', '2026-01-03T04:00:00Z', false],
    ['one millisecond after', '2026-01-03T04:00:00.001Z', true],
    ['newer than', '2026-01-04T04:00:00Z', true],
  ])(
    'names a failed reading only where it is newer than the stock: a failure %s the stock',
    async (_, failedAt, named) => {
      await shown({
        stock: stockOf([], [], 0, '2026-01-03T04:00:00Z'),
        lastFailure: new Date(failedAt),
      })

      const text = content()
      const failureNamed = text.includes('Der Bestand konnte')

      expect(text).toContain('Stand: 03.01.2026 05:00')
      expect(failureNamed).toBe(named)
    },
  )

  it('lists under "Nachkaufen" each item under its threshold with its quantity and its threshold, grouped by thousands', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 550)], []),
      lastFailure: null,
      warnings: [
        warning('Eisenbarren', 1500, 1000000),
        warning('Kurzschwert', 2, 3, 100, '+1'),
      ],
    })

    const rows = rowsOf('warnings')
    const headers = within(screen.getByTestId('warnings'))
      .getAllByRole('columnheader')
      .map((header) => header.textContent)
    const caption = screen
      .getByTestId('warnings')
      .querySelector('caption')?.textContent

    expect(caption).toBe('Nachkaufen')
    expect(headers).toStrictEqual([
      'Gegenstand',
      'Qualität',
      'Variante',
      'Bestand',
      'Schwelle',
    ])
    expect(rows).toStrictEqual([
      ['Eisenbarren', '', '', '1.500', '1.000.000'],
      ['Kurzschwert', '100', '+1', '2', '3'],
    ])
  })

  it('puts "Nachkaufen" above the Stadtlager and the Gildenlager and below the failed reading it names', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 5)], [holding('Kristall', 1)]),
      lastFailure: new Date('2026-01-03T04:00:00Z'),
      warnings: [warning('Eisenbarren', 5, 6)],
    })

    const text = content()
    const notice = text.indexOf('Der Bestand konnte')
    const nachkaufen = text.indexOf('Nachkaufen')
    const stadtlager = text.indexOf('Stadtlager')
    const gildenlager = text.indexOf('Gildenlager')

    expect(notice).toBeGreaterThan(-1)
    expect(notice).toBeLessThan(nachkaufen)
    expect(nachkaufen).toBeLessThan(stadtlager)
    expect(stadtlager).toBeLessThan(gildenlager)
  })

  it('shows no "Nachkaufen" where no item lies under its threshold', async () => {
    await shown({
      stock: stockOf([holding('Eisenbarren', 5)], []),
      lastFailure: null,
      warnings: [],
    })

    const text = content()

    expect(text).not.toContain('Nachkaufen')
    expect(screen.queryByTestId('warnings')).toBeNull()
  })

  it('shows no "Nachkaufen" where no reading is kept', async () => {
    await shown({
      stock: null,
      lastFailure: null,
      warnings: [warning('Eisenbarren', 0, 6)],
    })

    const text = content()

    expect(text).not.toContain('Nachkaufen')
  })

  it('shows the name of a warned item as text and never as markup', async () => {
    await shown({
      stock: stockOf([], []),
      lastFailure: null,
      warnings: [warning('<b>Axt</b>', 0, 1)],
    })

    const rows = rowsOf('warnings')
    const bold = screen.getByTestId('stock-page').querySelector('b')

    expect(rows).toStrictEqual([['<b>Axt</b>', '', '', '0', '1']])
    expect(bold).toBeNull()
  })

  it('leaves out the items the stock page does not show', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Eisenbarren', 400, null, null, 'Rohstoffe', false),
          holding('Zwirn', 50, null, null, 'Handwerksmaterial', true),
        ],
        [],
      ),
      lastFailure: null,
    })

    const rows = rowsOf('stadtlager')

    expect(rows).toStrictEqual([['Zwirn', '', '', '50']])
  })

  it('shows the items of a storage under the headings of their categories, each heading once, in the served order', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Kurzschwert', 3, 100, '+1', 'Schwerter'),
          holding('Kurzschwert', 1, 80, null, 'Schwerter'),
          holding('Zwirn', 5, null, null, 'Handwerksmaterial'),
          holding('Salz', 4, null, null, 'Handwerksmaterial'),
          holding('Mystischer Pfeil', 7, null, null, 'Munition - Bögen'),
        ],
        [],
      ),
      lastFailure: null,
    })

    const headings = within(screen.getByTestId('stadtlager'))
      .getAllByTestId('stock-category')
      .map((heading) => heading.textContent)
    const rows = rowsOf('stadtlager')

    expect(headings).toStrictEqual([
      'Schwerter',
      'Handwerksmaterial',
      'Munition - Bögen',
    ])
    expect(rows).toStrictEqual([
      ['Kurzschwert', '100', '+1', '3'],
      ['Kurzschwert', '80', '', '1'],
      ['Zwirn', '', '', '5'],
      ['Salz', '', '', '4'],
      ['Mystischer Pfeil', '', '', '7'],
    ])
  })

  it('stands each heading above the items of its category as the header of a group of rows, over all columns', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Kurzschwert', 3, null, null, 'Schwerter'),
          holding('Zwirn', 5, null, null, 'Handwerksmaterial'),
        ],
        [],
      ),
      lastFailure: null,
    })

    const groups = [
      ...screen.getByTestId('stadtlager').querySelectorAll('tbody'),
    ].map((group) => ({
      heading: group.querySelector('th')?.textContent,
      scope: group.querySelector('th')?.getAttribute('scope'),
      span: group.querySelector('th')?.getAttribute('colspan'),
      items: group.querySelectorAll('[data-testid=stock-row]').length,
    }))

    expect(groups).toStrictEqual([
      { heading: 'Schwerter', scope: 'rowgroup', span: '4', items: 1 },
      { heading: 'Handwerksmaterial', scope: 'rowgroup', span: '4', items: 1 },
    ])
  })

  it('stands each heading in the first row of its group, before its items', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Kurzschwert', 3, null, null, 'Schwerter'),
          holding('Zwirn', 5, null, null, 'Handwerksmaterial'),
        ],
        [],
      ),
      lastFailure: null,
    })

    const rows = [
      ...screen.getByTestId('stadtlager').querySelectorAll('tbody tr'),
    ].map((row) => row.firstElementChild?.textContent)

    expect(rows).toStrictEqual([
      'Schwerter',
      'Kurzschwert',
      'Handwerksmaterial',
      'Zwirn',
    ])
  })

  it('shows no heading where the holdings hold no category', async () => {
    await shown({
      stock: stockOf(
        [holding('Kurzschwert', 3), holding('Zwirn', 5)],
        [holding('Kristall', 240)],
      ),
      lastFailure: null,
    })

    const headings = screen.queryAllByTestId('stock-category')
    const rows = rowsOf('stadtlager')

    expect(headings).toStrictEqual([])
    expect(rows).toStrictEqual([
      ['Kurzschwert', '', '', '3'],
      ['Zwirn', '', '', '5'],
    ])
  })

  it('leaves no heading to a category of which the page shows no item', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Eisenbarren', 400, null, null, 'Rohstoffe', false),
          holding('Zwirn', 50, null, null, 'Handwerksmaterial'),
        ],
        [],
      ),
      lastFailure: null,
    })

    const headings = screen
      .getAllByTestId('stock-category')
      .map((heading) => heading.textContent)

    expect(headings).toStrictEqual(['Handwerksmaterial'])
  })

  it('says all items of a storage are left out where it holds items and shows none, and not that it holds none', async () => {
    await shown({
      stock: stockOf(
        [holding('Zwirn', 50, null, null, 'Handwerksmaterial', false)],
        [holding('Kristall', 240, null, null, 'Edelsteine', false)],
      ),
      lastFailure: null,
    })

    const text = content()

    expect(text).toContain('Stadtlager: alle Gegenstände ausgeblendet')
    expect(text).toContain('Gildenlager: alle Gegenstände ausgeblendet')
    expect(text).not.toContain('keine Gegenstände')
    expect(screen.queryByTestId('stadtlager')).toBeNull()
  })

  it('tells a storage that holds nothing from one whose items are all left out', async () => {
    await shown({
      stock: stockOf(
        [],
        [holding('Kristall', 240, null, null, 'Edelsteine', false)],
      ),
      lastFailure: null,
    })

    const text = content()

    expect(text).toContain('Stadtlager: keine Gegenstände')
    expect(text).toContain('Gildenlager: alle Gegenstände ausgeblendet')
    expect(text).not.toContain('Stadtlager: alle Gegenstände ausgeblendet')
    expect(text).not.toContain('Gildenlager: keine Gegenstände')
  })

  it('keeps an item under its threshold under "Nachkaufen" although the storage leaves it out', async () => {
    await shown({
      stock: stockOf(
        [
          holding('Eisenbarren', 400, null, null, 'Rohstoffe', false),
          holding('Salz', 30, null, null, 'Handwerksmaterial'),
        ],
        [],
      ),
      lastFailure: null,
      warnings: [warning('Eisenbarren', 400, 600)],
    })

    const warned = rowsOf('warnings')
    const listed = rowsOf('stadtlager')

    expect(warned).toStrictEqual([['Eisenbarren', '', '', '400', '600']])
    expect(listed).toStrictEqual([['Salz', '', '', '30']])
  })

  it('shows a failed load as the overview does', async () => {
    render(
      <LoginNavigation value={() => undefined}>
        <StockView
          api={apiServing(() => Promise.reject(new RequestFailed(500)))}
        />
      </LoginNavigation>,
    )
    await act(async () => undefined)

    expect(screen.getByTestId('status-panel').textContent).toBe(
      LOAD_FAILED_MESSAGE,
    )
  })
})
