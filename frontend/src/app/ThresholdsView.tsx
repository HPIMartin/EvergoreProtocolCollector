import { useState } from 'react'
import type { SubmitEvent } from 'react'

import type { ThresholdsApi } from '../api'
import { Unauthorized } from '../api'
import type { ThresholdItem, ThresholdOffer } from '../domain'
import { THRESHOLD_REFUSAL, thresholdEntryOf } from '../domain'
import { formatCount, StatusPanel } from '../ui'

import { LoadedView } from './LoadedView.tsx'
import { requestKeyOf } from './requestKey.ts'
import { failureOf, useLoad } from './useLoad.ts'

const RESERVED = 'Diese Seite ist den Händlern und dem Admin vorbehalten.'
const NOT_SAVED = 'Die Schwelle konnte nicht gespeichert werden.'
const NOT_CHOSEN = 'Die Auswahl konnte nicht gespeichert werden.'

export interface ThresholdsViewProps {
  readonly api: ThresholdsApi
}

export function ThresholdsView({ api }: ThresholdsViewProps) {
  const load = useLoad(() => api.thresholds(), requestKeyOf('thresholds', null))
  const [refusal, setRefusal] = useState<Unauthorized | null>(null)
  const shownLoad: typeof load = refusal === null ? load : failureOf(refusal)

  return (
    <section data-testid="thresholds-page">
      <h2 data-testid="view-title">Schwellen</h2>
      <LoadedView load={shownLoad} forbiddenMessage={RESERVED}>
        {(offers) =>
          offers.length === 0 ? (
            <p>Die Seite bietet noch keinen Gegenstand an.</p>
          ) : (
            <table data-testid="thresholds">
              <thead>
                <tr>
                  <th>Gegenstand</th>
                  <th>Qualität</th>
                  <th>Variante</th>
                  <th>Schwelle</th>
                  <th>Zeigen</th>
                </tr>
              </thead>
              <tbody>
                {offers.map((offer) => (
                  <ThresholdRow
                    key={`${offer.item}|${String(offer.quality)}|${String(offer.variant)}`}
                    offer={offer}
                    api={api}
                    onUnauthorized={setRefusal}
                  />
                ))}
              </tbody>
            </table>
          )
        }
      </LoadedView>
    </section>
  )
}

interface ThresholdRowProps {
  readonly offer: ThresholdOffer
  readonly api: ThresholdsApi
  readonly onUnauthorized: (refusal: Unauthorized) => void
}

function ThresholdRow({ offer, api, onUnauthorized }: ThresholdRowProps) {
  const label = labelOf(offer)
  const [kept, setKept] = useState(offer.threshold)
  const [entry, setEntry] = useState(shown(offer.threshold))
  const [message, setMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function save(event: SubmitEvent): Promise<void> {
    event.preventDefault()
    if (busy) {
      return
    }
    const read = thresholdEntryOf(entry)
    if (read === null) {
      setEntry(shown(kept))
      setMessage(THRESHOLD_REFUSAL)

      return
    }
    setBusy(true)
    try {
      await api.setThreshold(
        { item: offer.item, quality: offer.quality, variant: offer.variant },
        read.threshold,
      )
      setKept(read.threshold)
      setEntry(shown(read.threshold))
      setMessage(null)
    } catch (failure) {
      if (failure instanceof Unauthorized) {
        onUnauthorized(failure)

        return
      }
      setEntry(shown(kept))
      setMessage(NOT_SAVED)
    } finally {
      setBusy(false)
    }
  }

  return (
    <tr data-testid="threshold-row" aria-busy={busy}>
      <td>{offer.item}</td>
      <td>{offer.quality === null ? '' : String(offer.quality)}</td>
      <td>{offer.variant ?? ''}</td>
      <td>
        <form onSubmit={(event) => void save(event)}>
          <fieldset disabled={busy}>
            <input
              type="text"
              inputMode="numeric"
              aria-label={`Schwelle von ${label}`}
              value={entry}
              onChange={(event) => {
                setEntry(event.target.value)
              }}
            />
            <button type="submit" aria-label={`${label} speichern`}>
              Speichern
            </button>
          </fieldset>
          {message === null ? null : (
            <StatusPanel variant="error" message={message} />
          )}
        </form>
      </td>
      <td>
        {offer.shown === null ? null : (
          <ShownTick
            offer={offer}
            label={label}
            shown={offer.shown}
            api={api}
            onUnauthorized={onUnauthorized}
          />
        )}
      </td>
    </tr>
  )
}

interface ShownTickProps {
  readonly offer: ThresholdOffer
  readonly label: string
  readonly shown: boolean
  readonly api: ThresholdsApi
  readonly onUnauthorized: (refusal: Unauthorized) => void
}

function ShownTick({
  offer,
  label,
  shown: initial,
  api,
  onUnauthorized,
}: ShownTickProps) {
  const [kept, setKept] = useState(initial)
  const [ticked, setTicked] = useState(initial)
  const [message, setMessage] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function choose(wanted: boolean): Promise<void> {
    if (busy) {
      return
    }
    setBusy(true)
    setMessage(null)
    setTicked(wanted)
    try {
      await api.setShown(
        { item: offer.item, quality: offer.quality, variant: offer.variant },
        wanted,
      )
      setKept(wanted)
    } catch (failure) {
      if (failure instanceof Unauthorized) {
        onUnauthorized(failure)

        return
      }
      setTicked(kept)
      setMessage(NOT_CHOSEN)
    } finally {
      setBusy(false)
    }
  }

  return (
    <>
      <input
        type="checkbox"
        aria-label={`Zeigen von ${label}`}
        checked={ticked}
        aria-disabled={busy}
        onChange={(event) => {
          void choose(event.target.checked)
        }}
      />
      {message === null ? null : (
        <StatusPanel variant="error" message={message} />
      )}
    </>
  )
}

function labelOf(item: ThresholdItem): string {
  return [item.item, item.quality, item.variant]
    .filter((part) => part !== null)
    .join(' ')
}

function shown(threshold: number | null): string {
  return threshold === null ? '' : formatCount(threshold)
}
