import type { ReactNode } from 'react'

import type { HttpGet, HttpPost, HttpPut, SessionApi } from '../api'
import { httpProtocolApi, httpThresholdsApi } from '../api'
import type { LoginRole } from '../domain'
import { ADMIN, TRADER } from '../domain'
import type { NavigationLink } from '../ui'
import { PageFrame, StatusPanel } from '../ui'

import { AdminView } from './AdminView.tsx'
import { BankLedgerView } from './BankLedgerView.tsx'
import { ChangePasswordView } from './ChangePasswordView.tsx'
import { ExplanationView } from './ExplanationView.tsx'
import { LoginNavigation } from './LoginRequired.tsx'
import { OverviewView } from './OverviewView.tsx'
import { Redirect } from './Redirect.tsx'
import { StockView } from './StockView.tsx'
import { StorageLedgerView } from './StorageLedgerView.tsx'
import { ThresholdsView } from './ThresholdsView.tsx'
import { UsageNotice } from './UsageNotice.tsx'
import type { Route, RouteVisitor } from './route.ts'
import {
  adminPath,
  bankPath,
  overviewPath,
  stockPath,
  storagePath,
  thresholdsPath,
} from './route.ts'
import { hrefOf } from './href.ts'
import { useAccount } from './useAccount.ts'
import { useRouting } from './useRouting.ts'
import { useViewReport } from './useViewReport.ts'

const BRAND = 'Evergore Protocol Collector'

export interface AppProps {
  readonly get: HttpGet
  readonly post: HttpPost
  readonly put: HttpPut
  readonly session: SessionApi
  readonly navigate?: (target: string) => void
}

function navigateTheBrowser(target: string): void {
  window.location.assign(target)
}

export function App({
  get,
  post,
  put,
  session,
  navigate = navigateTheBrowser,
}: AppProps) {
  const { route, follow, replace } = useRouting()
  const api = httpProtocolApi(get, post)
  const thresholdsApi = httpThresholdsApi(get, put)
  const { account, role, noticeStands, onNoticeUnderstood } = useAccount(
    session,
    navigate,
    follow,
  )

  useViewReport(api, route)

  const view: RouteVisitor<ReactNode> = {
    overview: () => <OverviewView api={api} onFollow={follow} />,
    admin: () => <AdminView api={api} onFollow={follow} />,
    stock: () => <StockView api={api} />,
    thresholds: () => <ThresholdsView api={thresholdsApi} />,
    explanation: () => <ExplanationView />,
    password: () =>
      account?.canChangePassword === false ? (
        <Redirect href={hrefOf(overviewPath())} replace={replace} />
      ) : (
        <ChangePasswordView
          session={session}
          onChanged={() => follow(hrefOf(overviewPath()))}
          onNoAccount={() => follow(hrefOf(overviewPath()))}
        />
      ),
    bank: (avatar, page, sort) => (
      <BankLedgerView
        api={api}
        avatar={avatar}
        page={page}
        sort={sort}
        onFollow={follow}
      />
    ),
    storage: (avatar, page, sort) => (
      <StorageLedgerView
        api={api}
        avatar={avatar}
        page={page}
        sort={sort}
        onFollow={follow}
      />
    ),
    unknownPath: (path) => (
      <StatusPanel
        variant="error"
        message={`Für ${path} gibt es keine Ansicht.`}
      />
    ),
  }

  return (
    <LoginNavigation value={navigate}>
      <PageFrame
        brand={BRAND}
        navigation={navigationOf(route, role)}
        account={account}
        onFollow={follow}
      >
        {noticeStands ? (
          <UsageNotice onFollow={follow} onUnderstood={onNoticeUnderstood} />
        ) : null}
        {route.accept(view)}
      </PageFrame>
    </LoginNavigation>
  )
}

function navigationOf(
  route: Route,
  role: LoginRole | undefined,
): readonly NavigationLink[] {
  const overview: NavigationLink = {
    label: 'Übersicht',
    href: hrefOf(overviewPath()),
    current: false,
  }
  const stock = (current: boolean): NavigationLink => ({
    label: 'Bestand',
    href: hrefOf(stockPath()),
    current,
  })
  const thresholdLinks = (current: boolean): readonly NavigationLink[] =>
    role === TRADER || role === ADMIN
      ? [{ label: 'Schwellen', href: hrefOf(thresholdsPath()), current }]
      : []
  const adminLinks = (current: boolean): readonly NavigationLink[] =>
    role === ADMIN
      ? [{ label: 'Admin', href: hrefOf(adminPath()), current }]
      : []
  const others = [...thresholdLinks(false), ...adminLinks(false)]

  return route.accept<readonly NavigationLink[]>({
    overview: () => [{ ...overview, current: true }, stock(false), ...others],
    admin: () => [
      overview,
      stock(false),
      ...thresholdLinks(false),
      ...adminLinks(true),
    ],
    stock: () => [overview, stock(true), ...others],
    thresholds: () => [
      overview,
      stock(false),
      ...thresholdLinks(true),
      ...adminLinks(false),
    ],
    explanation: () => [overview, stock(false), ...others],
    password: () => [overview, stock(false), ...others],
    bank: (avatar) => [
      overview,
      stock(false),
      ...others,
      ...ledgersOf(avatar, 'bank'),
    ],
    storage: (avatar) => [
      overview,
      stock(false),
      ...others,
      ...ledgersOf(avatar, 'storage'),
    ],
    unknownPath: () => [overview, stock(false), ...others],
  })
}

function ledgersOf(
  avatar: string,
  shown: 'bank' | 'storage',
): readonly NavigationLink[] {
  return [
    {
      label: 'Bank',
      href: hrefOf(bankPath(avatar)),
      current: shown === 'bank',
    },
    {
      label: 'Lager',
      href: hrefOf(storagePath(avatar)),
      current: shown === 'storage',
    },
  ]
}
