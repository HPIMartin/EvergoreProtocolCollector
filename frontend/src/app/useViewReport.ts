import { useEffect, useEffectEvent, useRef } from 'react'

import type { ProtocolApi } from '../api'
import type { UsageReport } from '../domain'

import type { Route } from './route.ts'

export function useViewReport(api: ProtocolApi, route: Route): void {
  const report = viewReportOf(route)
  const key = JSON.stringify(report)
  const reportedLast = useRef<string | null>(null)
  const send = useEffectEvent(() => {
    api.report(report)
  })

  useEffect(() => {
    if (reportedLast.current === key) {
      return
    }
    reportedLast.current = key
    send()
  }, [key])
}

function viewReportOf(route: Route): UsageReport {
  return route.accept<UsageReport>({
    overview: () => ({ view: 'overview' }),
    admin: () => ({ view: 'admin' }),
    stock: () => ({ view: 'stock' }),
    thresholds: () => ({ view: 'thresholds' }),
    explanation: () => ({ view: 'explanation' }),
    password: () => ({ view: 'password' }),
    bank: (avatar) => ({ view: 'bank', avatar }),
    storage: (avatar) => ({ view: 'storage', avatar }),
    unknownPath: () => ({ view: 'none' }),
  })
}
