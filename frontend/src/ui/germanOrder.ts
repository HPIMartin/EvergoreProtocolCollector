const collator = new Intl.Collator('de-DE')

export const inGermanOrder = (left: string, right: string): number =>
  collator.compare(left, right)
