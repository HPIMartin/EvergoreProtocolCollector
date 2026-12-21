import type { ReactNode } from 'react'

import { LOAD_FAILED_MESSAGE, StatusPanel } from '../ui'

import { LoginRequired } from './LoginRequired.tsx'
import type { Load } from './useLoad.ts'

const ADMIN_ONLY = 'Diese Seite ist dem Admin vorbehalten.'

export interface LoadedViewProps<T> {
  readonly load: Load<T>
  readonly children: (value: T) => ReactNode
  readonly forbiddenMessage?: string
}

export function LoadedView<T>({
  load,
  children,
  forbiddenMessage = ADMIN_ONLY,
}: LoadedViewProps<T>) {
  return load.accept<ReactNode>({
    loading: () => <StatusPanel variant="loading" message="Wird geladen…" />,
    loaded: (value) => children(value),
    unauthorized: () => <LoginRequired />,
    forbidden: () => <StatusPanel variant="error" message={forbiddenMessage} />,
    noSuchPage: () => (
      <StatusPanel variant="error" message="Diese Seite gibt es nicht." />
    ),
    failed: () => <StatusPanel variant="error" message={LOAD_FAILED_MESSAGE} />,
  })
}
