import { describe, expect, it } from 'vitest'

import { THRESHOLD_REFUSAL, thresholdEntryOf } from './threshold.ts'

describe('the entry of a restock threshold', () => {
  it.each([
    ['1', 1],
    ['550', 550],
    ['1000000', 1000000],
    ['1.000.000', 1000000],
    ['1.500', 1500],
    ['12.345', 12345],
    ['999.999', 999999],
  ])('takes %s as the threshold %d', (entry, expected) => {
    const read = thresholdEntryOf(entry)

    expect(read).toStrictEqual({ threshold: expected })
  })

  it('takes an empty field as the removal of the threshold', () => {
    const read = thresholdEntryOf('')

    expect(read).toStrictEqual({ threshold: null })
  })

  it.each([
    '0',
    '-5',
    '+5',
    '2,5',
    'viel',
    '1.000.001',
    '1000001',
    '1.5',
    '10.00',
    '1..000',
    '.500',
    '1.500.',
    '1.50',
    '1.5000',
    '1 000',
    ' ',
    '2.5',
    '1e3',
    '99999999999999999999',
  ])('refuses %s as no whole number from 1 to 1.000.000', (entry) => {
    const read = thresholdEntryOf(entry)

    expect(read).toBeNull()
  })

  it('names the refusal the way the page says it', () => {
    expect(THRESHOLD_REFUSAL).toBe(
      'Eine Schwelle ist eine ganze Zahl von 1 bis 1.000.000.',
    )
  })
})
