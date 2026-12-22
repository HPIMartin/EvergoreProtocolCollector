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

interface Choice {
  readonly item: ThresholdItem
  readonly shown: boolean
}

interface Recording {
  readonly api: ThresholdsApi
  readonly settings: Setting[]
  readonly choices: Choice[]
}

function offer(
  item: string,
  threshold: number | null,
  quality: number | null = null,
  variant: string | null = null,
  shown: boolean | null = true,
): ThresholdOffer {
  return { item, quality, variant, threshold, shown }
}

function recording(
  read: () => Promise<readonly ThresholdOffer[]>,
  save: () => Promise<void> = () => Promise.resolve(),
  choose: () => Promise<void> = () => Promise.resolve(),
): Recording {
  const settings: Setting[] = []
  const choices: Choice[] = []

  return {
    settings,
    choices,
    api: {
      thresholds: read,
      setThreshold: (item, threshold) => {
        settings.push({ item, threshold })

        return save()
      },
      setShown: (item, shown) => {
        choices.push({ item, shown })

        return choose()
      },
    },
  }
}

function tickOf(label: string): HTMLInputElement {
  const tick = screen.getByRole('checkbox', { name: `Zeigen von ${label}` })
  if (!(tick instanceof HTMLInputElement)) {
    throw new TypeError('The tick is no field')
  }

  return tick
}

async function ticked(label: string): Promise<void> {
  await act(async () => {
    fireEvent.click(tickOf(label))
  })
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
  offer('Eisenbarren', 600, null, null, true),
  offer('Kristall', null, null, null, false),
  offer('Kurzschwert', 3, 100, '+1', null),
  offer('Kurzschwert', null, 80, null, true),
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

  it('heads a column "Zeigen"', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const headers = screen
      .getAllByRole('columnheader')
      .map((header) => header.textContent)

    expect(headers).toStrictEqual([
      'Gegenstand',
      'Qualität',
      'Variante',
      'Schwelle',
      'Zeigen',
    ])
  })

  it('offers a tick per item that a storage holds, named after the item, ticked where the stock page shows it', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const ticks = screen
      .getAllByRole('checkbox')
      .map((tick) => [
        tick.getAttribute('aria-label'),
        tick instanceof HTMLInputElement && tick.checked,
      ])

    expect(ticks).toStrictEqual([
      ['Zeigen von Eisenbarren', true],
      ['Zeigen von Kristall', false],
      ['Zeigen von Kurzschwert 80', true],
    ])
  })

  it('offers no tick where no storage holds the item', async () => {
    await shown(recording(() => Promise.resolve(OFFERED)))

    const ticks = within(rows()[2] as HTMLElement).queryAllByRole('checkbox')

    expect(ticks).toStrictEqual([])
  })

  it('saves a choice by itself once the tick changes, naming the item with its quality and variant, and sends no threshold', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)

    await ticked('Kurzschwert 80')

    const tick = tickOf('Kurzschwert 80').checked
    expect(tested.choices).toStrictEqual([
      {
        item: { item: 'Kurzschwert', quality: 80, variant: null },
        shown: false,
      },
    ])
    expect(tested.settings).toStrictEqual([])
    expect(tick).toBe(false)
  })

  it('puts an item on the stock page where its tick is set', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)

    await ticked('Kristall')

    const tick = tickOf('Kristall').checked
    expect(tested.choices).toStrictEqual([
      {
        item: { item: 'Kristall', quality: null, variant: null },
        shown: true,
      },
    ])
    expect(tick).toBe(true)
  })

  it('sends no choice where a threshold is saved', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)

    await saved('Eisenbarren', '700')

    expect(tested.settings).toHaveLength(1)
    expect(tested.choices).toStrictEqual([])
  })

  it('says so and shows the tick as it was where the service does not keep the choice', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => Promise.reject(new RequestFailed(500)),
    )
    await shown(tested)

    await ticked('Eisenbarren')

    const tick = tickOf('Eisenbarren').checked
    expect(tick).toBe(true)
    expect(screen.getByTestId('thresholds-page').textContent).toContain(
      'Die Auswahl konnte nicht gespeichert werden.',
    )
  })

  it('takes the message back once a later choice is kept', async () => {
    let asked = 0
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => {
        asked += 1

        return asked === 1
          ? Promise.reject(new RequestFailed(500))
          : Promise.resolve()
      },
    )
    await shown(tested)
    await ticked('Eisenbarren')

    await ticked('Eisenbarren')

    const tick = tickOf('Eisenbarren').checked
    expect(screen.queryByText(/Die Auswahl konnte nicht/)).toBeNull()
    expect(tick).toBe(false)
  })

  it('sends the browser to the login where the service answers a choice with 401', async () => {
    window.history.replaceState(null, '', '/thresholds')
    const navigated: string[] = []
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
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

    await ticked('Eisenbarren')

    expect(navigated).toStrictEqual(['/login?next=%2Fthresholds'])
    expect(screen.getByTestId('thresholds-page').textContent).not.toContain(
      'Die Auswahl konnte nicht gespeichert werden.',
    )
  })

  it('sends no second choice while one runs and marks the tick as disabled until it is kept', async () => {
    let keep: () => void = () => undefined
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () =>
        new Promise<void>((resolve) => {
          keep = resolve
        }),
    )
    await shown(tested)
    await ticked('Eisenbarren')
    const whileKeeping = tickOf('Eisenbarren').getAttribute('aria-disabled')

    await ticked('Eisenbarren')
    await act(async () => {
      keep()
    })

    const afterwards = tickOf('Eisenbarren').getAttribute('aria-disabled')
    expect({ whileKeeping, afterwards }).toStrictEqual({
      whileKeeping: 'true',
      afterwards: 'false',
    })
    expect(tested.choices).toHaveLength(1)
  })

  it('leaves the tick enabled while its save runs, so that it keeps the keyboard focus', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)

    await ticked('Eisenbarren')

    const disabled = tickOf('Eisenbarren').matches(':disabled')
    expect(disabled).toBe(false)
  })

  it('shows the tick as wanted while its save runs', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)

    await ticked('Eisenbarren')

    const tick = tickOf('Eisenbarren').checked
    expect(tick).toBe(false)
  })

  it('shows the choice the service kept last where a later choice fails', async () => {
    let asked = 0
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => {
        asked += 1

        return asked === 1
          ? Promise.resolve()
          : Promise.reject(new RequestFailed(500))
      },
    )
    await shown(tested)
    await ticked('Eisenbarren')

    await ticked('Eisenbarren')

    const tick = tickOf('Eisenbarren').checked
    expect(tick).toBe(false)
  })

  it('takes the message back once the next choice starts, so that a second failure is announced again', async () => {
    let asked = 0
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => {
        asked += 1

        return asked === 1
          ? Promise.reject(new RequestFailed(500))
          : new Promise<void>(() => undefined)
      },
    )
    await shown(tested)
    await ticked('Eisenbarren')

    await ticked('Eisenbarren')

    const message = screen.queryByText(/Die Auswahl konnte nicht/)
    expect(message).toBeNull()
  })

  it('takes a choice while the threshold of the same row is being saved', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)
    await saved('Eisenbarren', '700')
    const disabledWhileSaving = tickOf('Eisenbarren').matches(':disabled')

    await ticked('Eisenbarren')

    expect(disabledWhileSaving).toBe(false)
    expect(tested.choices).toHaveLength(1)
  })

  it('saves a threshold while the choice of the same row is being saved', async () => {
    const tested = recording(
      () => Promise.resolve(OFFERED),
      () => Promise.resolve(),
      () => new Promise<void>(() => undefined),
    )
    await shown(tested)
    await ticked('Eisenbarren')

    await saved('Eisenbarren', '700')

    expect(tested.settings).toHaveLength(1)
  })

  it('keeps an unsaved threshold of the same row and of another row where a choice is saved', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)
    fireEvent.change(fieldOf('Eisenbarren'), { target: { value: '700' } })
    fireEvent.change(fieldOf('Kristall'), { target: { value: '9' } })

    await ticked('Eisenbarren')

    const sameRow = fieldOf('Eisenbarren').value
    const otherRow = fieldOf('Kristall').value
    expect({ sameRow, otherRow }).toStrictEqual({
      sameRow: '700',
      otherRow: '9',
    })
  })

  it('keeps the tick of the same row and of another row where a threshold is saved', async () => {
    const tested = recording(() => Promise.resolve(OFFERED))
    await shown(tested)
    await ticked('Eisenbarren')
    await ticked('Kristall')

    await saved('Eisenbarren', '700')

    const sameRow = tickOf('Eisenbarren').checked
    const otherRow = tickOf('Kristall').checked
    expect({ sameRow, otherRow }).toStrictEqual({
      sameRow: false,
      otherRow: true,
    })
  })
})
