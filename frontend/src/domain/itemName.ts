import type { StockItem } from './stockItem.ts'

export function nameOfItem(named: StockItem): string {
  return [named.item, named.quality, named.variant]
    .filter((part) => part !== null)
    .join(' ')
}
