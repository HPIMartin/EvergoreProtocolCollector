import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import type { ThresholdsApi } from '../api'
import { Forbidden, RequestFailed, Unauthorized } from '../api'
import type { ThresholdItem, ThresholdOffer } from '../domain'
import { LOAD_FAILED_MESSAGE } from '../ui'

import { LoginNavigation } from './LoginRequired.tsx'
import { ThresholdsView } from './ThresholdsView.tsx'

afterEach(cleanup)

interface Setting {
  readonly item: ThresholdItem
  readonly threshold: number | null
}

interface Recording {
  readonly api: ThresholdsApi
  readonly settings: Setting[]
}

function offer(
  item: string,
  threshold: number | null,
  quality: number | null = null,
  variant: string | null = null,
): ThresholdOffer {
  return { item, quality, variant, threshold }
}

function recording(
  read: () => Promise<readonly ThresholdOffer[]>,
  save: () => Promise<void> = () => Promise.resolve(),
): Recording {
  const settings: Setting[] = []

  return {
    settings,
    api: {
      thresholds: read,
      setThreshold: (item, threshold) => {
        settings.push({ item, threshold })

        return save()
      },
    },
  }
}

async function shown(tested: Recording): Promise<void> {
  render(
    <LoginNavigation value={() => undefined}>
      <ThresholdsView api={tested.api} />
    </LoginNavigation>,
  )
  await act(async () => undefined)
}

function rows(): HTMLElement[] {
  return screen.queryAllByTestId('threshold-row')
}

function fieldOf(label: string): HTMLInputElement {
  const field = screen.getByLabelText(`Schwelle von ${label}`)
  if (!(field instanceof HTMLInputElement)) {
    throw new TypeError('The threshold is no field')
  }

  return field
}

async function saved(label: string, entry: string): Promise<void> {
  fireEvent.change(fieldOf(label), { target: { value: entry } })
  await act(async () => {
    fireEvent.click(screen.getByRole('button', { name: `${label} speichern` }))
  })
}

async function submittedWhileBusy(label: string): Promise<void> {
  const form = fieldOf(label).closest('form')
  if (form === null) {
    throw new TypeError('The threshold is in no form')
  }
  await act(async () => {
    fireEvent.submit(form)
  })
}

function disabledOf(label: string): { field: boolean; button: boolean } {
  return {
    field: fieldOf(label).matches(':disabled'),
    button: screen
      .getByRole('button', { name: `${label} speichern` })
      .matches(':disabled'),
  }
}

const OFFERED = [
  offer('Eisenbarren', 600),
  offer('Kristall', null),
  offer('Kurzschwert', 3, 100, '+1'),
  offer('Kurzschwert', null, 80),
]

describe('the page "Schwellen"', () => {
  it('is headed "Schwellen"', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const title = screen.getByTestId('view-title').textContent

    expect(title).toBe('Schwellen')
  })

  it('offers each item with its quality and its variant', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const offered = rows().map((row) =>
      [...within(row).getAllByRole('cell')]
        .slice(0, 3)
        .map((cell) => cell.textContent),
    )

    expect(offered).toStrictEqual([
      ['Eisenbarren', '', ''],
      ['Kristall', '', ''],
      ['Kurzschwert', '100', '+1'],
      ['Kurzschwert', '80', ''],
    ])
  })

  it('shows the threshold of an item in a field and an empty field where it has none', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const shownThresholds = rows().map(
      (row) => within(row).getByRole<HTMLInputElement>('textbox').value,
    )

    expect(shownThresholds).toStrictEqual(['600', '', '3', ''])
  })

  it('shows a threshold grouped by thousands', async () => {
    await shown(
      recording(() => Promise.resolve([offer('Eisenbarren', 1000000)])),
    )

    const shownThreshold = fieldOf('Eisenbarren').value

    expect(shownThreshold).toBe('1.000.000')
  })

  it.each([
    ['1.000.000', 1000000, '1.000.000'],
    ['1000000', 1000000, '1.000.000'],
    ['1.500', 1500, '1.500'],
    ['1', 1, '1'],
  ])(
    'saves the entry %s as the threshold %d and shows it as %s',
    async (entry, threshold, kept) => {
      const tested = recording(() => Promise.resolve(OFFERED))
      await shown(tested)

      await saved('Eisenbarren', entry)

      expect(tested.settings).toStrictEqual([
        {
          item: { item: 'Eisenbarren', quality: null, variant: null },
          threshold,
        },
      ])
      const shownValue = fieldOf('Eisenbarren').value
      expect(shownValue).toBe(kept)
      expect(screen.queryByText(/Eine Schwelle ist/)).toBeNull()
    },
  )

  it('saves the threshold of an item with its quality and its variant apart from the others of its name', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)

    await saved('Kurzschwert 80', '5')

    expect(tested.settings).toStrictEqual([
      {
        item: { item: 'Kurzschwert', quality: 80, variant: null },
        threshold: 5,
      },
    ])
    const shownValue = fieldOf('Kurzschwert 100 +1').value
    expect(shownValue).toBe('3')
  })

  it.each(['0', '-5', '+5', '2,5', 'viel', '1.000.001', '1.5', '10.00'])(
    'refuses the entry %s, saves nothing and shows the threshold it kept',
    async (entry) => {
      const tested = recording(() => Promise.resolve(OFFERED))
      await shown(tested)

      await saved('Eisenbarren', entry)

      expect(tested.settings).toStrictEqual([])
      const shownValue = fieldOf('Eisenbarren').value
      expect(shownValue).toBe('600')
      expect(screen.getByTestId('thresholds-page').textContent).toContain(
        'Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000.',
      )
    },
  )

  it('marks the row busy while the service keeps the threshold and no more once it is kept', async () => {
    let keep: () => void = () => undefined
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () =>
        new Promise<void>((resolve) => {
          keep = resolve
        }),
    )
    await shown(tested)
    const rowOfTheItem = rows()[0]

    fireEvent.change(fieldOf('Eisenbarren'), { target: { value: '700' } })
    await act(async () => {
      fireEvent.click(
        screen.getByRole('button', { name: 'Eisenbarren speichern' }),
      )
    })
    const whileKeeping = rowOfTheItem?.getAttribute('aria-busy')
    await act(async () => {
      keep()
    })
    const afterwards = rowOfTheItem?.getAttribute('aria-busy')

    expect({ whileKeeping, afterwards }).toStrictEqual({
      whileKeeping: 'true',
      afterwards: 'false',
    })
  })

  it('is not busy where it refuses the entry', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    await saved('Eisenbarren', 'viel')

    const busy = rows()[0]?.getAttribute('aria-busy')
    expect(busy).toBe('false')
  })

  it('removes the threshold of an item whose field is saved empty', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)

    await saved('Eisenbarren', '')

    expect(tested.settings).toStrictEqual([
      {
        item: { item: 'Eisenbarren', quality: null, variant: null },
        threshold: null,
      },
    ])
    const shownValue = fieldOf('Eisenbarren').value
    expect(shownValue).toBe('')
  })

  it('takes the refusal back once a valid entry is saved', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)
    await saved('Eisenbarren', '0')

    await saved('Eisenbarren', '700')

    expect(screen.queryByText(/Eine Schwelle ist/)).toBeNull()
  })

  it('says so and keeps the threshold it had where the service does not keep the new one', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.reject(new RequestFailed(500)),
    )
    await shown(tested)

    await saved('Eisenbarren', '700')

    const shownValue = fieldOf('Eisenbarren').value
    expect(shownValue).toBe('600')
    expect(screen.getByTestId('thresholds-page').textContent).toContain(
      'Die Schwelle konnte nicht gespeichert werden.',
    )
  })

  it('tells a login without the trader or the admin role that the page is reserved and offers no item', async () => {
    await shown(recording(() => Promise.reject(new Forbidden())))

    const shownPage = screen.getByTestId('thresholds-page').textContent

    expect(shownPage).toContain(
      'Diese Seite ist den Händlern und dem Admin vorbehalten.',
    )
    const shownRows = rows()
    expect(shownRows).toStrictEqual([])
    expect(screen.queryAllByRole('textbox')).toStrictEqual([])
  })

  it('says the data could not be loaded where the service fails', async () => {
    await shown(recording(() => Promise.reject(new RequestFailed(500))))

    const shownPage = screen.getByTestId('thresholds-page').textContent

    expect(shownPage).toContain(LOAD_FAILED_MESSAGE)
  })

  it('offers no row where the service offers no item', async () => {
    await shown(recording(() => Promise.resolve([])))

    const shownRows = rows()
    expect(shownRows).toStrictEqual([])
  })

  it('says the page offers no item where the service offers none', async () => {
    await shown(recording(() => Promise.resolve([])))

    const shownPage = screen.getByTestId('thresholds-page').textContent

    expect(shownPage).toContain('Die Seite bietet noch keinen Gegenstand an.')
    expect(screen.queryByTestId('status-panel')).toBeNull()
  })

  it('sends no second save while one runs', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)
    await saved('Eisenbarren', '700')

    await saved('Eisenbarren', '800')

    expect(tested.settings).toHaveLength(1)
  })

  it('takes no second submit of the form while a save runs', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)
    await saved('Eisenbarren', '700')

    await submittedWhileBusy('Eisenbarren')

    expect(tested.settings).toHaveLength(1)
  })

  it('disables the field and the button of a row while its save runs and no more once it is kept', async () => {
    let keep: () => void = () => undefined
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () =>
        new Promise<void>((resolve) => {
          keep = resolve
        }),
    )
    await shown(tested)
    await saved('Eisenbarren', '700')
    const whileKeeping = disabledOf('Eisenbarren')
    await act(async () => {
      keep()
    })
    const afterwards = disabledOf('Eisenbarren')

    expect({ whileKeeping, afterwards }).toStrictEqual({
      whileKeeping: { field: true, button: true },
      afterwards: { field: false, button: false },
    })
  })

  it('shows the threshold the service kept where a second submit is made while the first runs and fails', async () => {
    const answers: { resolve: () => void; reject: (error: unknown) => void }[] =
      []
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () =>
        new Promise<void>((resolve, reject) => {
          answers.push({ resolve, reject })
        }),
    )
    await shown(tested)
    await saved('Eisenbarren', '700')
    await submittedWhileBusy('Eisenbarren')
    await act(async () => {
      answers[0]?.resolve()
    })
    await act(async () => {
      answers[1]?.reject(new RequestFailed(500))
    })

    const shownValue = fieldOf('Eisenbarren').value

    expect(shownValue).toBe('700')
  })

  it('sends the browser to the login where the service answers a save with 401', async () => {
    window.history.replaceState(null, '', '/thresholds')
    const navigated: string[] = []
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.reject(new Unauthorized()),
    )
    render(
      <LoginNavigation
        value={(target) => {
          navigated.push(target)
        }}
      >
        <ThresholdsView api={tested.api} />
      </LoginNavigation>,
    )
    await act(async () => undefined)

    await saved('Eisenbarren', '700')

    expect(navigated).toStrictEqual(['/login?next=%2Fthresholds'])
    expect(screen.getByTestId('thresholds-page').textContent).not.toContain(
      'Die Schwelle konnte nicht gespeichert werden.',
    )
  })
})
