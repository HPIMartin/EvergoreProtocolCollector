import { Link } from './Link.tsx'

type PageStep = 'previous' | 'next'

export interface PaginationProps {
  readonly previousHref: string | null
  readonly nextHref: string | null
  readonly onFollow?: (href: string) => void
  readonly onTurn?: (step: PageStep) => void
}

export function Pagination({
  previousHref,
  nextHref,
  onFollow,
  onTurn,
}: PaginationProps) {
  const followedAs = (step: PageStep) =>
    onFollow === undefined
      ? undefined
      : (href: string) => {
          onTurn?.(step)
          onFollow(href)
        }

  return (
    <nav className="pagination">
      {previousHref === null ? null : (
        <Link
          href={previousHref}
          onFollow={followedAs('previous')}
          className="pagination__previous"
          testId="pagination-previous"
        >
          Zurück
        </Link>
      )}
      {nextHref === null ? null : (
        <Link
          href={nextHref}
          onFollow={followedAs('next')}
          className="pagination__next"
          testId="pagination-next"
        >
          Weiter
        </Link>
      )}
    </nav>
  )
}
