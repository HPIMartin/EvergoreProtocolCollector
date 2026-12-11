import { useEffect, useRef, useState } from 'react'

import type { Account, Role } from '../domain'
import { ADMIN, MEMBER, TRADER, isRole } from '../domain'
import { formatTimestamp, LOAD_FAILED_MESSAGE, StatusPanel } from '../ui'

export interface AccountListProps {
  readonly accounts: readonly Account[]
  readonly reset: (name: string) => Promise<string>
  readonly setRole: (name: string, role: Role) => Promise<void>
}

export function AccountList({ accounts, reset, setRole }: AccountListProps) {
  const [roles, setRoles] = useState<ReadonlyMap<string, Role>>(new Map())
  const [roleChangesInFlight, setRoleChangesInFlight] = useState<
    ReadonlySet<string>
  >(new Set())
  const [failedRoles, setFailedRoles] = useState<ReadonlySet<string>>(new Set())
  const [asking, setAsking] = useState<string | null>(null)
  const [outcomes, setOutcomes] = useState<ReadonlyMap<string, Outcome>>(
    new Map(),
  )
  const [closedAt, setClosedAt] = useState<string | null>(null)
  const [resetsInFlight, setResetsInFlight] = useState<ReadonlySet<string>>(
    new Set(),
  )

  function closeQuestionOf(name: string): void {
    setAsking(null)
    setClosedAt(name)
  }

  function resetPasswordOf(name: string): void {
    closeQuestionOf(name)
    setResetsInFlight((before) => new Set(before).add(name))
    setOutcomes((before) => withoutOutcomeOf(before, name))
    const settle = (outcome: Outcome): void => {
      setResetsInFlight((before) => withoutName(before, name))
      setOutcomes((before) => new Map(before).set(name, outcome))
    }
    reset(name).then(
      (password) => {
        settle({ kind: 'issued', password })
      },
      () => {
        settle({ kind: 'failed' })
      },
    )
  }

  function chooseRoleOf(name: string, role: Role): void {
    setRoleChangesInFlight((before) => new Set(before).add(name))
    setFailedRoles((before) => withoutName(before, name))
    setRole(name, role).then(
      () => {
        setRoleChangesInFlight((before) => withoutName(before, name))
        setRoles((before) => new Map(before).set(name, role))
      },
      () => {
        setRoleChangesInFlight((before) => withoutName(before, name))
        setFailedRoles((before) => new Set(before).add(name))
      },
    )
  }

  return (
    <>
      <h3 data-testid="accounts-title">Konten</h3>
      <table className="data-table" data-testid="accounts">
        <thead>
          <tr>
            <th className="data-table__cell">Name</th>
            <th className="data-table__cell">Rolle</th>
            <th className="data-table__cell">Ruht</th>
            <th className="data-table__cell">Letzte Anmeldung</th>
            <th className="data-table__cell" aria-label="Aktion" />
          </tr>
        </thead>
        <tbody>
          {accounts.map((account) => (
            <tr
              key={account.name}
              className="data-table__row"
              data-testid="account-row"
            >
              <td className="data-table__cell" data-testid="account-name">
                {account.name}
              </td>
              <td className="data-table__cell">
                <RoleField
                  account={account}
                  held={roles.get(account.name) ?? account.role}
                  inFlight={roleChangesInFlight.has(account.name)}
                  failed={failedRoles.has(account.name)}
                  onChoose={(role) => {
                    chooseRoleOf(account.name, role)
                  }}
                />
              </td>
              <td className="data-table__cell" data-testid="account-rests">
                {account.rests ? 'ruht' : ''}
              </td>
              <td className="data-table__cell" data-testid="account-last-login">
                {account.lastLogin === null
                  ? 'noch nie'
                  : formatTimestamp(account.lastLogin.toISOString())}
              </td>
              <td className="data-table__cell">
                <div aria-live="polite">
                  <OutcomeOf outcome={outcomes.get(account.name)} />
                  {asking === account.name ? (
                    <ResetQuestion
                      name={account.name}
                      onConfirm={() => {
                        resetPasswordOf(account.name)
                      }}
                      onCancel={() => {
                        closeQuestionOf(account.name)
                      }}
                    />
                  ) : null}
                </div>
                {asking === account.name ||
                resetsInFlight.has(account.name) ? null : (
                  <ResetButton
                    focusOnMount={closedAt === account.name}
                    onClick={() => {
                      setClosedAt(null)
                      setAsking(account.name)
                    }}
                  />
                )}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </>
  )
}

const ROLE_LABELS: Readonly<Record<Role, string>> = {
  [MEMBER]: 'Mitglied',
  [TRADER]: 'Händler',
  [ADMIN]: 'Admin',
}

interface RoleFieldProps {
  readonly account: Account
  readonly held: Role
  readonly inFlight: boolean
  readonly failed: boolean
  readonly onChoose: (role: Role) => void
}

function RoleField({
  account,
  held,
  inFlight,
  failed,
  onChoose,
}: RoleFieldProps) {
  if (account.own) {
    return <span data-testid="account-role">{ROLE_LABELS[held]}</span>
  }

  return (
    <>
      <select
        data-testid="account-role"
        aria-label={`Rolle von ${account.name}`}
        value={held}
        disabled={inFlight}
        onChange={(event) => {
          if (isRole(event.target.value)) {
            onChoose(event.target.value)
          }
        }}
      >
        <option value={MEMBER}>{ROLE_LABELS[MEMBER]}</option>
        <option value={TRADER}>{ROLE_LABELS[TRADER]}</option>
        <option value={ADMIN}>{ROLE_LABELS[ADMIN]}</option>
      </select>
      <div aria-live="polite">
        {failed ? (
          <StatusPanel variant="error" message={LOAD_FAILED_MESSAGE} />
        ) : null}
      </div>
    </>
  )
}

function withoutName(names: ReadonlySet<string>, name: string): Set<string> {
  const without = new Set(names)
  without.delete(name)

  return without
}

type Outcome =
  | { readonly kind: 'issued'; readonly password: string }
  | { readonly kind: 'failed' }

function withoutOutcomeOf(
  outcomes: ReadonlyMap<string, Outcome>,
  name: string,
): ReadonlyMap<string, Outcome> {
  const without = new Map(outcomes)
  without.delete(name)

  return without
}

function OutcomeOf({ outcome }: { readonly outcome: Outcome | undefined }) {
  if (outcome === undefined) {
    return null
  }

  return outcome.kind === 'issued' ? (
    <span data-testid="account-issued">{outcome.password}</span>
  ) : (
    <StatusPanel variant="error" message={LOAD_FAILED_MESSAGE} />
  )
}

interface ResetButtonProps {
  readonly focusOnMount: boolean
  readonly onClick: () => void
}

function ResetButton({ focusOnMount, onClick }: ResetButtonProps) {
  const button = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (focusOnMount) {
      button.current?.focus()
    }
  }, [focusOnMount])

  return (
    <button
      ref={button}
      type="button"
      data-testid="account-reset"
      onClick={onClick}
    >
      Passwort zurücksetzen
    </button>
  )
}

interface ResetQuestionProps {
  readonly name: string
  readonly onConfirm: () => void
  readonly onCancel: () => void
}

function ResetQuestion({ name, onConfirm, onCancel }: ResetQuestionProps) {
  const confirm = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    confirm.current?.focus()
  }, [])

  return (
    <>
      <span data-testid="reset-question">{`Passwort von ${name} wirklich zurücksetzen?`}</span>
      <button
        ref={confirm}
        type="button"
        data-testid="reset-confirm"
        onClick={onConfirm}
      >
        Zurücksetzen
      </button>
      <button type="button" data-testid="reset-cancel" onClick={onCancel}>
        Abbrechen
      </button>
    </>
  )
}
