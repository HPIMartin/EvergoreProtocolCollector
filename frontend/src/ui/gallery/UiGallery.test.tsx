import {
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import { UiGallery } from './UiGallery.tsx'

const headersOf = (sectionTestId: string): (string | null)[] =>
  within(screen.getByTestId(sectionTestId))
    .getAllByTestId('column-label')
    .map((header) => header.textContent)

const cellsOf = (sectionTestId: string, columnKey: string): (string | null)[] =>
  within(screen.getByTestId(sectionTestId))
    .getAllByTestId(`cell-${columnKey}`)
    .map((cell) => cell.textContent)

const ownTextsOf = (sectionTestId: string, columnKey: string): string[] =>
  within(screen.getByTestId(sectionTestId))
    .getAllByTestId(`cell-${columnKey}`)
    .map((cell) =>
      Array.from(cell.childNodes)
        .filter((node) => node.nodeType === Node.TEXT_NODE)
        .map((node) => node.textContent ?? '')
        .join(''),
    )

describe('UiGallery', () => {
  afterEach(cleanup)

  it('frames the page with the navigation', () => {
    render(<UiGallery />)

    const labels = within(screen.getByLabelText('Hauptnavigation'))
      .getAllByRole('link')
      .map((link) => link.textContent)

    expect(labels).toEqual(['Übersicht', 'Bank', 'Lager'])
  })

  it('shows the overview with the columns of the guild sheet', () => {
    render(<UiGallery />)

    const headers = headersOf('gallery-overview')

    expect(headers).toEqual([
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

  it('shows the guild position with one figure that is not computed yet', () => {
    render(<UiGallery />)

    const stats = within(screen.getByTestId('gallery-position')).getByTestId(
      'stat-header',
    )

    const figures = Array.from(stats.children).map((stat) => stat.textContent)

    expect(figures).toStrictEqual([
      'Gildenbank119.334.247',
      'Gildenlagerwert20.231.794',
      'Gildenspende104.597.124',
      'Handwerkssubventionen39.441.922',
      'Noch offennoch nicht berechnet',
    ])
  })

  it('marks the figure that is not computed yet apart from a number', () => {
    render(<UiGallery />)

    expect(screen.getByTestId('stat-unknown').dataset.absent).toBe('true')
  })

  it('lets a reader work the figure switch, so its selected state is visible', () => {
    render(<UiGallery />)

    fireEvent.click(screen.getByLabelText('Vor Abzügen'))

    expect(
      (screen.getByLabelText('Vor Abzügen') as HTMLInputElement).checked,
    ).toBe(true)
  })

  it('shows what a number cell says when it cannot answer', () => {
    render(<UiGallery />)

    const notes = within(screen.getByTestId('gallery-overview'))
      .getAllByTestId('cell-mark')
      .map((mark) => mark.textContent)

    expect(notes).toStrictEqual([
      '!Kein Wert: für diese Zeile noch nicht berechnet.',
      '!Für diese Zeile sind die Jagdtage noch nicht gezählt.',
    ])
  })

  it('sorts the overview by avatar', () => {
    render(<UiGallery />)

    const texts = ownTextsOf('gallery-overview', 'avatar')

    expect(texts).toEqual(['Aargh', 'Alessia', 'Bambor', 'Evildead', 'Fugger'])
  })

  it('shows a row whose sums the last collection did not refresh', () => {
    render(<UiGallery />)

    const overview = within(screen.getByTestId('gallery-overview'))
    const marked = overview
      .getAllByTestId('data-row')
      .filter((row) => row.dataset.stale === 'true')

    const markText = overview.getByTestId('row-mark').textContent

    expect(marked).toHaveLength(1)
    expect(markText).toContain(
      'Veraltete Zahlen. Letzte erfolgreiche Aktualisierung vom',
    )
  })

  it('values the overview in German gold notation', () => {
    render(<UiGallery />)

    const cells = cellsOf('gallery-overview', 'guildValue')

    expect(cells).toEqual([
      '!Kein Wert: für diese Zeile noch nicht berechnet.–',
      '-97.550',
      '1.170',
      '97.965',
      '-1.053.554',
    ])
  })

  it('closes the overview with the guild-wide total row', () => {
    render(<UiGallery />)

    const total = within(screen.getByTestId('gallery-overview')).getByTestId(
      'total-row',
    )

    expect(total.textContent).toBe(
      '!Enthält mindestens eine Zeile mit veralteten Zahlen.' +
        'Gilde161.565247.0531.722.4102.688.891-1.051.969' +
        '!Für mindestens eine Zeile sind die Jagdtage noch nicht gezählt.–––',
    )
  })

  it('shows the ledger with its newest entry first', () => {
    render(<UiGallery />)

    const cells = cellsOf('gallery-ledger', 'occurredAt')

    expect(cells).toEqual([
      '10.07.2022 14:23',
      '10.07.2022 09:41',
      '09.07.2022 22:07',
      '09.07.2022 21:44',
      '08.07.2022 19:12',
    ])
  })

  it('shows a loading, an empty and an error state', () => {
    render(<UiGallery />)

    const variants = within(screen.getByTestId('gallery-states'))
      .getAllByTestId('status-panel')
      .map((panel) => panel.dataset.variant)

    expect(variants).toEqual(['loading', 'empty', 'error'])
  })

  it('shows a table that has no rows', () => {
    render(<UiGallery />)

    const panel = within(screen.getByTestId('gallery-empty')).getByTestId(
      'status-panel',
    )

    expect(panel.textContent).toBe(
      'Für diesen Zeitraum sind keine Bewegungen verzeichnet.',
    )
  })

  it('shows the course chart of a month, one with a wide gap in time, one of 31 nights and one of zeros only', () => {
    render(<UiGallery />)

    const scales = {
      tops: screen
        .queryAllByTestId('course-chart-scale-top')
        .map((label) => label.textContent),
      foots: screen
        .queryAllByTestId('course-chart-scale-foot')
        .map((label) => label.textContent),
    }

    expect(scales).toStrictEqual({
      tops: ['4.000', '800', '1.880'],
      foots: ['0', '0', '0', '0'],
    })
  })
})
