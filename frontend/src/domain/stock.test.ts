import { describe, expect, it } from 'vitest'

import type { StockHolding } from './stock.ts'
import { stockGroupsOf } from './stock.ts'

function holding(
  item: string,
  category: string | null,
  shown = true,
): StockHolding {
  return { item, quality: null, variant: null, quantity: 1, category, shown }
}

describe('the groups of a storage', () => {
  it('holds no group where the storage holds no item', () => {
    const groups = stockGroupsOf([])

    expect(groups).toStrictEqual([])
  })

  it('names each category once, with its items in the served order', () => {
    const swords = holding('Kurzschwert', 'Schwerter')
    const thread = holding('Zwirn', 'Handwerksmaterial')
    const salt = holding('Salz', 'Handwerksmaterial')

    const groups = stockGroupsOf([swords, thread, salt])

    expect(groups).toStrictEqual([
      { category: 'Schwerter', holdings: [swords] },
      { category: 'Handwerksmaterial', holdings: [thread, salt] },
    ])
  })

  it('puts the categories in the order of their first item', () => {
    const arrows = holding('Mystischer Pfeil', 'Munition - Bögen')
    const swords = holding('Kurzschwert', 'Schwerter')

    const groups = stockGroupsOf([arrows, swords])

    const categories = groups.map((group) => group.category)

    expect(categories).toStrictEqual(['Munition - Bögen', 'Schwerter'])
  })

  it('names a category once although other categories come between its items', () => {
    const first = holding('Kurzschwert', 'Schwerter')
    const between = holding('Zwirn', 'Handwerksmaterial')
    const last = holding('Gladius', 'Schwerter')

    const groups = stockGroupsOf([first, between, last])

    expect(groups).toStrictEqual([
      { category: 'Schwerter', holdings: [first, last] },
      { category: 'Handwerksmaterial', holdings: [between] },
    ])
  })

  it('leaves out the items the stock page does not show, and a category of which it shows none', () => {
    const hidden = holding('Kurzschwert', 'Schwerter', false)
    const thread = holding('Zwirn', 'Handwerksmaterial')
    const salt = holding('Salz', 'Handwerksmaterial', false)

    const groups = stockGroupsOf([hidden, thread, salt])

    expect(groups).toStrictEqual([
      { category: 'Handwerksmaterial', holdings: [thread] },
    ])
  })

  it('holds no group where the stock page shows no item of the storage', () => {
    const groups = stockGroupsOf([
      holding('Zwirn', 'Handwerksmaterial', false),
      holding('Kurzschwert', null, false),
    ])

    expect(groups).toStrictEqual([])
  })

  it('holds the items of a stock kept without categories in one group with no category', () => {
    const sword = holding('Kurzschwert', null)
    const thread = holding('Zwirn', null)

    const groups = stockGroupsOf([sword, thread])

    expect(groups).toStrictEqual([
      { category: null, holdings: [sword, thread] },
    ])
  })
})
