import { Link } from '../ui'

import { hrefOf } from './href.ts'
import { explanationPath } from './route.ts'

const BEFORE_THE_LINK =
  'Hinweis: Die App zeichnet auf, wann ihr euch anmeldet und welche Ansichten und Optionen ihr nutzt, damit wir sehen, was die Gilde braucht. IP-Adressen zeichnet sie dabei nicht auf. Mehr dazu auf der Seite „'
const THE_LINK = 'So entstehen eure Zahlen'
const AFTER_THE_LINK = '“.'

export interface UsageNoticeProps {
  readonly onFollow: (href: string) => void
  readonly onUnderstood: () => void
}

export function UsageNotice({ onFollow, onUnderstood }: UsageNoticeProps) {
  return (
    <section className="usage-notice" data-testid="usage-notice">
      <p data-testid="usage-notice-text">
        {BEFORE_THE_LINK}
        <Link href={hrefOf(explanationPath())} onFollow={onFollow}>
          {THE_LINK}
        </Link>
        {AFTER_THE_LINK}
      </p>
      <button type="button" onClick={onUnderstood}>
        Verstanden
      </button>
    </section>
  )
}
