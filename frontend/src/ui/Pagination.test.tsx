import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it } from 'vitest'

import { Pagination } from './Pagination.tsx'

describe('Pagination', () => {
  afterEach(cleanup)

  it('offers both directions when there is a page before and after this one', () => {
    render(
      <Pagination
        previousHref="/avatars/Calix/bank"
        nextHref="/avatars/Calix/bank?page=2"
      />,
    )

    const previous = screen
      .getByTestId('pagination-previous')
      .getAttribute('href')
    const next = screen.getByTestId('pagination-next').getAttribute('href')

    expect({ previous, next }).toStrictEqual({
      previous: '/avatars/Calix/bank',
      next: '/avatars/Calix/bank?page=2',
    })
  })

  it('offers no way back from the first page', () => {
    render(
      <Pagination previousHref={null} nextHref="/avatars/Calix/bank?page=1" />,
    )

    expect(screen.queryByTestId('pagination-previous')).toBeNull()
  })

  it('offers no way forward from the last page', () => {
    render(
      <Pagination previousHref="/avatars/Calix/bank?page=2" nextHref={null} />,
    )

    expect(screen.queryByTestId('pagination-next')).toBeNull()
  })

  it('reports the link that was clicked instead of letting the browser reload', () => {
    const followed: string[] = []
    render(
      <Pagination
        previousHref="/avatars/Calix/bank"
        nextHref="/avatars/Calix/bank?page=2"
        onFollow={(href) => {
          followed.push(href)
        }}
      />,
    )

    fireEvent.click(screen.getByTestId('pagination-next'))

    expect(followed).toStrictEqual(['/avatars/Calix/bank?page=2'])
  })
})

describe('Pagination turn report', () => {
  afterEach(cleanup)

  it.each([
    ['pagination-next', 'next', '/avatars/Calix/bank?page=2'],
    ['pagination-previous', 'previous', '/avatars/Calix/bank'],
  ])(
    'tells the step of the link and follows it when %s is clicked',
    (testId, step, href) => {
      const followed: string[] = []
      const turned: string[] = []
      render(
        <Pagination
          previousHref="/avatars/Calix/bank"
          nextHref="/avatars/Calix/bank?page=2"
          onFollow={(target) => {
            followed.push(target)
          }}
          onTurn={(turn) => {
            turned.push(turn)
          }}
        />,
      )

      fireEvent.click(screen.getByTestId(testId))

      expect({ turned, followed }).toStrictEqual({
        turned: [step],
        followed: [href],
      })
    },
  )
})
