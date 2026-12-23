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
import { RequestFailed, Unauthorized } from '../api'
import type {
  CourseReading,
  RestockWarning,
  Stock,
  StockCourse,
  StockHolding,
  StockItem,
  StockPage,
} from '../domain'
import { loginAddressFor } from '../domain'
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

type PageToShow = Omit<StockPage, 'warnings'> & {
  readonly warnings?: readonly RestockWarning[]
}

interface Courses {
  readonly asked: StockItem[]
  readonly navigated: string[]
}

function reading(
  readAt: string,
  stadtlager: number,
  gildenlager: number,
): CourseReading {
  return { readAt: new Date(readAt), stadtlager, gildenlager }
}

function courseOf(...readings: readonly CourseReading[]): StockCourse {
  return { recentFrom: new Date('2026-01-01T00:00:00Z'), readings }
}

const TWO_READINGS = courseOf(
  reading('2026-01-03T04:00:00Z', 1200, 500),
  reading('2026-01-01T04:00:00Z', 1500, 0),
)

async function showingCourses(
  page: PageToShow,
  answer: (item: StockItem) => Promise<StockCourse>,
): Promise<Courses> {
  const courses: Courses = { asked: [], navigated: [] }
  const served: StockPage = { warnings: [], ...page }
  const api: ProtocolApi = {
    ...apiServing(() => Promise.resolve(served)),
    stockCourse: (item) => {
      courses.asked.push(item)

      return answer(item)
    },
  }
  render(
    <LoginNavigation value={(target) => courses.navigated.push(target)}>
      <StockView api={api} />
    </LoginNavigation>,
  )
  await act(async () => undefined)

  return courses
}

async function showingTheCourse(
  page: PageToShow,
  course: StockCourse = TWO_READINGS,
): Promise<Courses> {
  return showingCourses(page, () => Promise.resolve(course))
}

function openerIn(place: string, label: string): HTMLElement | null {
  return within(screen.getByTestId(place)).queryByRole('button', {
    name: `Verlauf von ${label}`,
  })
}

function expandedOf(place: string, label: string): string | null | undefined {
  return openerIn(place, label)?.getAttribute('aria-expanded')
}

async function pressTheItem(place: string, label: string): Promise<void> {
  const opener = openerIn(place, label)
  expect(opener, `the button of ${label} in ${place}`).not.toBeNull()
  if (opener !== null) {
    fireEvent.click(opener)
    await act(async () => undefined)
  }
}

async function openCourse(place: string, label: string): Promise<void> {
  await pressTheItem(place, label)
  const expanded = expandedOf(place, label)
  expect(expanded, `the course of ${label} in ${place} is open`).toBe('true')
}

function theCourse(): HTMLElement | null {
  return screen.queryByTestId('stock-course')
}

function headingOfTheCourse(): string | null | undefined {
  return screen.queryByTestId('stock-course-heading')?.textContent
}

async function closeTheCourse(): Promise<void> {
  const course = theCourse()
  expect(course, 'the open course').not.toBeNull()
  const close =
    course === null
      ? null
      : within(course).queryByRole('button', { name: 'Verlauf schließen' })
  expect(close, 'the close button of the open course').not.toBeNull()
  if (close !== null) {
    fireEvent.click(close)
    await act(async () => undefined)
  }
}

function readingsOfTheCourse(): string[][] {
  const course = theCourse()
  expect(course, 'the open course').not.toBeNull()

  return course === null
    ? []
    : within(course)
        .queryAllByTestId('stock-course-reading')
        .map((row) => [...row.children].map((cell) => cell.textContent))
}

function deferred<T>(): {
  readonly promise: Promise<T>
  readonly resolve: (value: T) => void
} {
  let resolve: (value: T) => void = () => undefined
  const promise = new Promise<T>((done) => {
    resolve = done
  })

  return { promise, resolve }
}

describe('StockView, the course of an item', () => {
  it('offers the name of an item in a storage as a button that is not expanded, with the text unchanged', async () => {
    await shown({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })

    const opener = openerIn('stadtlager', 'Zwirn')
    const text = opener?.textContent
    const expanded = expandedOf('stadtlager', 'Zwirn')

    expect(opener).not.toBeNull()
    expect(text).toBe('Zwirn')
    expect(expanded).toBe('false')
  })

  it('offers the name of an item under "Nachkaufen" as a button too', async () => {
    await shown({
      stock: stockOf([], []),
      lastFailure: null,
      warnings: [warning('Zwirn', 50, 100)],
    })

    const opener = openerIn('warnings', 'Zwirn')
    const text = opener?.textContent
    const expanded = expandedOf('warnings', 'Zwirn')

    expect(opener).not.toBeNull()
    expect(text).toBe('Zwirn')
    expect(expanded).toBe('false')
  })

  it.each([
    ['an item with neither', holding('Zwirn', 1), 'Zwirn'],
    [
      'an item with a quality and a variant',
      holding('Kurzschwert', 1, 100, '+1'),
      'Kurzschwert 100 +1',
    ],
    ['an item with a quality', holding('Kurzschwert', 1, 80), 'Kurzschwert 80'],
    [
      'an item with a variant',
      holding('Kurzschwert', 1, null, '+1'),
      'Kurzschwert +1',
    ],
  ])(
    'names the button of %s in German with the item, its quality and its variant',
    async (_, held, label) => {
      await shown({
        stock: stockOf([held], []),
        lastFailure: null,
      })

      const opener = openerIn('stadtlager', label)

      expect(opener).not.toBeNull()
    },
  )

  it.each([
    ['an item with neither', holding('Zwirn', 1), 'Zwirn', null, null],
    [
      'an item with a quality and a variant',
      holding('Kurzschwert', 1, 100, '+1'),
      'Kurzschwert 100 +1',
      100,
      '+1',
    ],
    [
      'an item with a quality only',
      holding('Kurzschwert', 1, 80),
      'Kurzschwert 80',
      80,
      null,
    ],
  ])(
    'asks the service once for the course of the item of the row, %s',
    async (_, held, label, quality, variant) => {
      const courses = await showingTheCourse({
        stock: stockOf([held], []),
        lastFailure: null,
      })

      await openCourse('stadtlager', label)

      expect(courses.asked).toStrictEqual([
        { item: held.item, quality, variant },
      ])
    },
  )

  it('asks the service for the course of an item of "Nachkaufen" by the item of its row', async () => {
    const courses = await showingTheCourse({
      stock: stockOf([], []),
      lastFailure: null,
      warnings: [warning('Kurzschwert', 2, 3, 100, '+1')],
    })

    await openCourse('warnings', 'Kurzschwert 100 +1')

    expect(courses.asked).toStrictEqual([
      { item: 'Kurzschwert', quality: 100, variant: '+1' },
    ])
  })

  it('heads the open course "Verlauf:" with the item, its quality and its variant', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Kurzschwert', 2, 100, '+1')], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Kurzschwert 100 +1')
    const heading = headingOfTheCourse()

    expect(heading).toBe('Verlauf: Kurzschwert 100 +1')
  })

  it('marks the button of the open course as expanded and no other', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50), holding('Salz', 30)], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Zwirn')
    const opened = expandedOf('stadtlager', 'Zwirn')
    const other = expandedOf('stadtlager', 'Salz')

    expect(opened).toBe('true')
    expect(other).toBe('false')
  })

  it('stands the course in a row of its own right under the row it was opened from, across the four columns of a storage', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50), holding('Salz', 30)], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Zwirn')

    const itemRow = openerIn('stadtlager', 'Zwirn')?.closest('tr')
    const courseRow = theCourse()
    const span = courseRow?.querySelector('td')?.getAttribute('colspan')

    expect(courseRow?.tagName).toBe('TR')
    expect(itemRow?.nextElementSibling).toBe(courseRow)
    expect(courseRow?.children).toHaveLength(1)
    expect(span).toBe('4')
  })

  it('stands the course under a row of "Nachkaufen" across its five columns', async () => {
    await showingTheCourse({
      stock: stockOf([], []),
      lastFailure: null,
      warnings: [warning('Zwirn', 50, 100), warning('Salz', 5, 9)],
    })

    await openCourse('warnings', 'Zwirn')

    const itemRow = openerIn('warnings', 'Zwirn')?.closest('tr')
    const courseRow = theCourse()
    const span = courseRow?.querySelector('td')?.getAttribute('colspan')

    expect(itemRow?.nextElementSibling).toBe(courseRow)
    expect(span).toBe('5')
  })

  it('lists the readings under "Zeitpunkt", "Stadtlager" and "Gildenlager", in the served order, with Berlin moments and grouped quantities', async () => {
    await showingTheCourse(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      courseOf(
        reading('2026-01-03T04:00:00Z', 1200, 500),
        reading('2026-01-02T04:00:00Z', 1000, 500),
        reading('2026-01-01T04:00:00Z', 1500, 0),
      ),
    )

    await openCourse('stadtlager', 'Zwirn')

    const headers = within(screen.getByTestId('stock-course'))
      .getAllByRole('columnheader')
      .map((header) => header.textContent)
    const readings = readingsOfTheCourse()

    expect(headers).toStrictEqual(['Zeitpunkt', 'Stadtlager', 'Gildenlager'])
    expect(readings).toStrictEqual([
      ['03.01.2026 05:00', '1.200', '500'],
      ['02.01.2026 05:00', '1.000', '500'],
      ['01.01.2026 05:00', '1.500', '0'],
    ])
  })

  it('shows the rows of the stock beside the open course unchanged', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50), holding('Salz', 30)], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Zwirn')
    const rows = rowsOf('stadtlager')

    expect(rows).toStrictEqual([
      ['Zwirn', '', '', '50'],
      ['Salz', '', '', '30'],
    ])
  })

  it('closes the course with a button of its own', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })
    await openCourse('stadtlager', 'Zwirn')

    await closeTheCourse()
    const course = theCourse()
    const expanded = expandedOf('stadtlager', 'Zwirn')

    expect(course).toBeNull()
    expect(expanded).toBe('false')
  })

  it('closes the course with the button of its item', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })
    await openCourse('stadtlager', 'Zwirn')

    await pressTheItem('stadtlager', 'Zwirn')
    const course = theCourse()
    const expanded = expandedOf('stadtlager', 'Zwirn')

    expect(course).toBeNull()
    expect(expanded).toBe('false')
  })

  it('puts the keyboard focus on the button of the item after the close button closed the course', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })
    await openCourse('stadtlager', 'Zwirn')

    await closeTheCourse()
    const focused = document.activeElement
    const opener = openerIn('stadtlager', 'Zwirn')

    expect(opener).not.toBeNull()
    expect(focused).toBe(opener)
  })

  it('shows one course at a time over the page: opening another closes the first, in another table too', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], [holding('Salz', 30)]),
      lastFailure: null,
    })
    await openCourse('stadtlager', 'Zwirn')

    await openCourse('gildenlager', 'Salz')
    const courses = screen.queryAllByTestId('stock-course')
    const heading = headingOfTheCourse()
    const first = expandedOf('stadtlager', 'Zwirn')
    const second = expandedOf('gildenlager', 'Salz')

    expect(courses).toHaveLength(1)
    expect(heading).toBe('Verlauf: Salz')
    expect(first).toBe('false')
    expect(second).toBe('true')
  })

  it('shows the course of an item with a row in several tables only under the row it was opened from', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], [holding('Zwirn', 20)]),
      lastFailure: null,
      warnings: [warning('Zwirn', 70, 100)],
    })

    await openCourse('gildenlager', 'Zwirn')
    const where = screen
      .queryAllByTestId('stock-course')
      .map((course) => course.closest('table')?.getAttribute('data-testid'))
    const stadtlager = expandedOf('stadtlager', 'Zwirn')
    const warnings = expandedOf('warnings', 'Zwirn')

    expect(where).toStrictEqual(['gildenlager'])
    expect(stadtlager).toBe('false')
    expect(warnings).toBe('false')
  })

  it('shows the course of an item opened from "Nachkaufen" under that row, though a storage holds the item too', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
      warnings: [warning('Zwirn', 50, 100)],
    })

    await openCourse('warnings', 'Zwirn')
    const where = screen
      .queryAllByTestId('stock-course')
      .map((course) => course.closest('table')?.getAttribute('data-testid'))
    const stadtlager = expandedOf('stadtlager', 'Zwirn')
    const warnings = expandedOf('warnings', 'Zwirn')

    expect(where).toStrictEqual(['warnings'])
    expect(stadtlager).toBe('false')
    expect(warnings).toBe('true')
  })

  it.each([['Kurzschwert 100'], ['Kurzschwert 80'], ['Kurzschwert 100 +1']])(
    'opens the course of %s alone among rows of one name that differ in quality or variant',
    async (label) => {
      const labels = ['Kurzschwert 100', 'Kurzschwert 80', 'Kurzschwert 100 +1']
      await showingTheCourse({
        stock: stockOf(
          [
            holding('Kurzschwert', 1, 100),
            holding('Kurzschwert', 2, 80),
            holding('Kurzschwert', 3, 100, '+1'),
          ],
          [],
        ),
        lastFailure: null,
      })

      await openCourse('stadtlager', label)
      const courses = screen.queryAllByTestId('stock-course')
      const heading = headingOfTheCourse()
      const expanded = labels.map((other) => expandedOf('stadtlager', other))

      expect(courses).toHaveLength(1)
      expect(heading).toBe(`Verlauf: ${label}`)
      expect(expanded).toStrictEqual(
        labels.map((other) => String(other === label)),
      )
    },
  )

  it('asks the service again for a course that could not be loaded, where it is opened again', async () => {
    const answers = [
      () => Promise.reject(new RequestFailed(500)),
      () => Promise.resolve(TWO_READINGS),
    ]
    const courses = await showingCourses(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      () => answers.shift()?.() ?? Promise.reject(new Error()),
    )
    await openCourse('stadtlager', 'Zwirn')
    await pressTheItem('stadtlager', 'Zwirn')

    await openCourse('stadtlager', 'Zwirn')
    const readings = readingsOfTheCourse()

    expect(readings).toHaveLength(2)
    expect(courses.asked).toHaveLength(2)
  })

  it('shows that the course is loading, inside the course', async () => {
    const pending = deferred<StockCourse>()
    await showingCourses(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      () => pending.promise,
    )

    await openCourse('stadtlager', 'Zwirn')
    const text = theCourse()?.textContent

    expect(text).toContain('Wird geladen…')
  })

  it('says the course could not be loaded, with neither list nor chart, and leaves the stock on the page', async () => {
    await showingCourses(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      () => Promise.reject(new RequestFailed(500)),
    )

    await openCourse('stadtlager', 'Zwirn')
    const text = theCourse()?.textContent
    const list = screen.queryByTestId('stock-course-readings')
    const readings = screen.queryAllByTestId('stock-course-reading')
    const chart = screen.queryByTestId('course-chart')
    const rows = rowsOf('stadtlager')

    expect(text).toContain(LOAD_FAILED_MESSAGE)
    expect(list).toBeNull()
    expect(readings).toStrictEqual([])
    expect(chart).toBeNull()
    expect(rows).toStrictEqual([['Zwirn', '', '', '50']])
  })

  it('leads to the login page where the login ended while the course loads', async () => {
    const courses = await showingCourses(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      () => Promise.reject(new Unauthorized()),
    )

    await openCourse('stadtlager', 'Zwirn')
    const wanted = loginAddressFor(
      window.location.pathname + window.location.search,
    )

    expect(courses.navigated).toStrictEqual([wanted])
  })

  it('shows nothing of a late answer for a course closed meanwhile', async () => {
    const late = deferred<StockCourse>()
    await showingCourses(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      () => late.promise,
    )
    await openCourse('stadtlager', 'Zwirn')
    await pressTheItem('stadtlager', 'Zwirn')

    await act(async () => {
      late.resolve(TWO_READINGS)
    })
    const course = theCourse()
    const list = screen.queryByTestId('stock-course-readings')
    const text = content()

    expect(course).toBeNull()
    expect(list).toBeNull()
    expect(text).not.toContain('1.500')
  })

  it('shows nothing of a late answer for a course replaced meanwhile', async () => {
    const first = deferred<StockCourse>()
    const second = deferred<StockCourse>()
    const answers = new Map([
      ['Zwirn', first],
      ['Salz', second],
    ])
    await showingCourses(
      {
        stock: stockOf([holding('Zwirn', 50), holding('Salz', 30)], []),
        lastFailure: null,
      },
      (item) => answers.get(item.item)?.promise ?? Promise.reject(new Error()),
    )
    await openCourse('stadtlager', 'Zwirn')
    await openCourse('stadtlager', 'Salz')

    await act(async () => {
      second.resolve(courseOf(reading('2026-01-02T04:00:00Z', 7, 8)))
      first.resolve(TWO_READINGS)
    })
    const readings = readingsOfTheCourse()
    const courses = screen.queryAllByTestId('stock-course')
    const text = content()

    expect(readings).toStrictEqual([['02.01.2026 05:00', '7', '8']])
    expect(courses).toHaveLength(1)
    expect(text).not.toContain('1.500')
  })

  it('words nothing of a failed reading in the course, which the notice above the stock keeps', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: new Date('2026-01-04T04:00:00Z'),
    })

    await openCourse('stadtlager', 'Zwirn')
    const inTheCourse = theCourse()?.textContent
    const onThePage = content()

    expect(inTheCourse).not.toContain('nicht gelesen werden')
    expect(onThePage).toContain(
      'Der Bestand konnte am 04.01.2026 05:00 nicht gelesen werden.',
    )
  })
})

const ONCE_READ = 'In diesem Zeitraum wurde der Bestand nur einmal gelesen.'

function pointsOfTheChart(storage: string): number {
  return screen.queryAllByTestId(`course-chart-point-${storage}`).length
}

describe('StockView, the chart of a course', () => {
  it.each([
    ['two readings', TWO_READINGS, 2],
    [
      'three readings',
      courseOf(
        reading('2026-01-03T04:00:00Z', 1200, 500),
        reading('2026-01-02T04:00:00Z', 1000, 500),
        reading('2026-01-01T04:00:00Z', 1500, 0),
      ),
      3,
    ],
  ])(
    'draws the chart of %s with a point per reading and storage',
    async (_, course, readings) => {
      await showingTheCourse(
        { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
        course,
      )

      await openCourse('stadtlager', 'Zwirn')
      const stadtlager = pointsOfTheChart('stadtlager')
      const gildenlager = pointsOfTheChart('gildenlager')

      expect(stadtlager).toBe(readings)
      expect(gildenlager).toBe(readings)
    },
  )

  it('stands the chart in the course above the list of the readings', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Zwirn')
    const ids = [...(theCourse()?.querySelectorAll('[data-testid]') ?? [])].map(
      (element) => element.getAttribute('data-testid'),
    )
    const chart = ids.indexOf('course-chart')
    const list = ids.indexOf('stock-course-readings')

    expect(chart).toBeGreaterThan(-1)
    expect(list).toBeGreaterThan(chart)
  })

  it('says the stock was read once, and draws no chart, where the course holds a single reading, the list staying', async () => {
    await showingTheCourse(
      { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
      courseOf(reading('2026-01-03T04:00:00Z', 1200, 500)),
    )

    await openCourse('stadtlager', 'Zwirn')
    const text = theCourse()?.textContent
    const chart = screen.queryByTestId('course-chart')
    const readings = readingsOfTheCourse()

    expect(text).toContain(ONCE_READ)
    expect(chart).toBeNull()
    expect(readings).toStrictEqual([['03.01.2026 05:00', '1.200', '500']])
  })

  it('says nothing of a single reading where the course holds two or more', async () => {
    await showingTheCourse({
      stock: stockOf([holding('Zwirn', 50)], []),
      lastFailure: null,
    })

    await openCourse('stadtlager', 'Zwirn')
    const text = theCourse()?.textContent

    expect(text).not.toContain(ONCE_READ)
  })
})

const OLD_READINGS = {
  recentFrom: new Date('2026-01-01T04:00:00Z'),
  readings: [
    reading('2026-01-31T04:00:00Z', 1500, 50),
    reading('2026-01-15T04:00:00Z', 1500, 50),
    reading('2026-01-01T04:00:00Z', 1000, 50),
    reading('2026-01-01T03:59:00Z', 1000, 2000),
  ],
}

const RECENT = ['31.01.2026 05:00', '15.01.2026 05:00', '01.01.2026 05:00']

const ALL = [...RECENT, '01.01.2026 04:59']

function momentsOfTheList(): string[] {
  return readingsOfTheCourse().map((row) => row[0] ?? '')
}

function optionsOfThePeriod(): string[] {
  const labels = theCourse()?.querySelectorAll(
    '[data-testid=switch-course-period] label',
  )

  return [...(labels ?? [])].map((label) => label.textContent)
}

function chosenPeriod(): string[] {
  const chosen = theCourse()?.querySelectorAll(
    '[data-testid=switch-course-period] input:checked',
  )

  return [...(chosen ?? [])].map(
    (input) => input.parentElement?.textContent ?? '',
  )
}

function labelOfTheChart(testId: string): string | null | undefined {
  return theCourse()?.querySelector(`[data-testid=${testId}]`)?.textContent
}

async function switchTheCourseTo(label: string): Promise<void> {
  const course = theCourse()
  expect(course, 'the open course').not.toBeNull()
  const radio =
    course === null
      ? null
      : within(course).queryByRole('radio', { name: label })
  expect(radio, `the option ${label} of the open course`).not.toBeNull()
  if (radio !== null) {
    fireEvent.click(radio)
    await act(async () => undefined)
  }
}

async function showingTheOldReadings(): Promise<Courses> {
  return showingTheCourse(
    {
      stock: stockOf([holding('Zwirn', 50), holding('Salz', 30)], []),
      lastFailure: null,
    },
    OLD_READINGS,
  )
}

describe('StockView, the period of a course', () => {
  it('offers "Letzte 30 Tage" and "Alles" as the "Zeitraum" of the course, the first one chosen', async () => {
    await showingTheOldReadings()

    await openCourse('stadtlager', 'Zwirn')
    const legend = theCourse()?.querySelector('legend')?.textContent
    const options = optionsOfThePeriod()
    const chosen = chosenPeriod()

    expect(legend).toBe('Zeitraum')
    expect(options).toStrictEqual(['Letzte 30 Tage', 'Alles'])
    expect(chosen).toStrictEqual(['Letzte 30 Tage'])
  })

  it('stands the switch above the chart', async () => {
    await showingTheOldReadings()

    await openCourse('stadtlager', 'Zwirn')
    const ids = [...(theCourse()?.querySelectorAll('[data-testid]') ?? [])].map(
      (element) => element.getAttribute('data-testid'),
    )
    const period = ids.indexOf('switch-course-period')
    const chart = ids.indexOf('course-chart')

    expect(period).toBeGreaterThan(-1)
    expect(chart).toBeGreaterThan(period)
  })

  it('opens on the last 30 days: the readings from the edge on, one exactly at the edge included and one a minute older left out', async () => {
    await showingTheOldReadings()

    await openCourse('stadtlager', 'Zwirn')
    const moments = momentsOfTheList()

    expect(moments).toStrictEqual(RECENT)
  })

  it('draws the chart of the last 30 days with the scale of those readings alone', async () => {
    await showingTheOldReadings()

    await openCourse('stadtlager', 'Zwirn')
    const stadtlager = pointsOfTheChart('stadtlager')
    const gildenlager = pointsOfTheChart('gildenlager')
    const top = labelOfTheChart('course-chart-scale-top')
    const first = labelOfTheChart('course-chart-moment-first')
    const last = labelOfTheChart('course-chart-moment-last')

    expect([stadtlager, gildenlager]).toStrictEqual([3, 3])
    expect(top).toBe('1.500')
    expect(first).toBe('01.01.2026 05:00')
    expect(last).toBe('31.01.2026 05:00')
  })

  it('lists every reading after the switch to "Alles"', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')

    await switchTheCourseTo('Alles')
    const moments = momentsOfTheList()

    expect(moments).toStrictEqual(ALL)
  })

  it('draws every reading with the scale of all of them after the switch to "Alles"', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')

    await switchTheCourseTo('Alles')
    const stadtlager = pointsOfTheChart('stadtlager')
    const gildenlager = pointsOfTheChart('gildenlager')
    const top = labelOfTheChart('course-chart-scale-top')
    const first = labelOfTheChart('course-chart-moment-first')

    expect([stadtlager, gildenlager]).toStrictEqual([4, 4])
    expect(top).toBe('2.000')
    expect(first).toBe('01.01.2026 04:59')
  })

  it('reads "Alles" as the chosen "Zeitraum" after the switch', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')

    await switchTheCourseTo('Alles')
    const chosen = chosenPeriod()

    expect(chosen).toStrictEqual(['Alles'])
  })

  it('shows list, chart and scale of the last 30 days again at the switch back to "Letzte 30 Tage"', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')
    await switchTheCourseTo('Alles')

    await switchTheCourseTo('Letzte 30 Tage')
    const moments = momentsOfTheList()
    const points = pointsOfTheChart('stadtlager')
    const top = labelOfTheChart('course-chart-scale-top')
    const chosen = chosenPeriod()

    expect(moments).toStrictEqual(RECENT)
    expect(points).toBe(3)
    expect(top).toBe('1.500')
    expect(chosen).toStrictEqual(['Letzte 30 Tage'])
  })

  it('asks the service nothing again at a switch', async () => {
    const courses = await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')

    await switchTheCourseTo('Alles')
    await switchTheCourseTo('Letzte 30 Tage')

    expect(courses.asked).toHaveLength(1)
  })

  it('opens the course of the same item again on the last 30 days after a switch to "Alles"', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')
    await switchTheCourseTo('Alles')
    await pressTheItem('stadtlager', 'Zwirn')

    await openCourse('stadtlager', 'Zwirn')
    const chosen = chosenPeriod()
    const moments = momentsOfTheList()

    expect(chosen).toStrictEqual(['Letzte 30 Tage'])
    expect(moments).toStrictEqual(RECENT)
  })

  it('opens another item\'s course on the last 30 days after a switch to "Alles"', async () => {
    await showingTheOldReadings()
    await openCourse('stadtlager', 'Zwirn')
    await switchTheCourseTo('Alles')

    await openCourse('stadtlager', 'Salz')
    const chosen = chosenPeriod()
    const moments = momentsOfTheList()

    expect(chosen).toStrictEqual(['Letzte 30 Tage'])
    expect(moments).toStrictEqual(RECENT)
  })

  describe('where the last 30 days hold a single reading and older ones are kept', () => {
    const gone: StockCourse = {
      recentFrom: new Date('2026-02-15T04:00:00Z'),
      readings: [
        reading('2026-02-15T04:00:00Z', 0, 0),
        reading('2026-01-31T04:00:00Z', 0, 0),
        reading('2026-01-01T04:00:00Z', 50, 0),
      ],
    }

    it('still offers the switch and says the stock was read once', async () => {
      await showingTheCourse(
        { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
        gone,
      )

      await openCourse('stadtlager', 'Zwirn')
      const options = optionsOfThePeriod()
      const text = theCourse()?.textContent
      const moments = momentsOfTheList()

      expect(options).toStrictEqual(['Letzte 30 Tage', 'Alles'])
      expect(text).toContain(ONCE_READ)
      expect(moments).toStrictEqual(['15.02.2026 05:00'])
    })

    it('lists all readings and draws the chart on "Alles", the sentence gone', async () => {
      await showingTheCourse(
        { stock: stockOf([holding('Zwirn', 50)], []), lastFailure: null },
        gone,
      )
      await openCourse('stadtlager', 'Zwirn')

      await switchTheCourseTo('Alles')
      const moments = momentsOfTheList()
      const points = pointsOfTheChart('stadtlager')
      const text = theCourse()?.textContent

      expect(moments).toStrictEqual([
        '15.02.2026 05:00',
        '31.01.2026 05:00',
        '01.01.2026 05:00',
      ])
      expect(points).toBe(3)
      expect(text).not.toContain(ONCE_READ)
    })
  })
})
