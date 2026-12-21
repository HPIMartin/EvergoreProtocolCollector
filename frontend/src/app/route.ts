import type { LedgerSort } from '../api'

const SEPARATOR = '/'
const AVATARS = 'avatars'
const OVERVIEW = 'overview'
const ADMIN = 'admin'
const STOCK = 'stock'
const THRESHOLDS = 'thresholds'
const EXPLANATION = 'explanation'
const PASSWORD_SEGMENT = 'password'
const BANK = 'bank'
const STORAGE = 'storage'
const LEDGER_SEGMENT_COUNT = 3
const DEFAULT_PAGE = 0
const DEFAULT_SORT_COLUMN = 'timestamp'
const DEFAULT_SORT_DIRECTION = 'descending'

export const PAGE = 'page'
export const SORT = 'sort'
export const DIRECTION = 'direction'

export interface RouteVisitor<R> {
  overview: () => R
  admin: () => R
  stock: () => R
  thresholds: () => R
  explanation: () => R
  password: () => R
  bank: (avatar: string, page: number, sort: LedgerSort | null) => R
  storage: (avatar: string, page: number, sort: LedgerSort | null) => R
  unknownPath: (path: string) => R
}

export interface Route {
  accept: <R>(visitor: RouteVisitor<R>) => R
}

export function overviewPath(): string {
  return `${SEPARATOR}${OVERVIEW}`
}

export function adminPath(): string {
  return `${SEPARATOR}${ADMIN}`
}

export function stockPath(): string {
  return `${SEPARATOR}${STOCK}`
}

export function thresholdsPath(): string {
  return `${SEPARATOR}${THRESHOLDS}`
}

export function explanationPath(): string {
  return `${SEPARATOR}${EXPLANATION}`
}

export function passwordPath(): string {
  return `${SEPARATOR}${PASSWORD_SEGMENT}`
}

export function bankPath(avatar: string): string {
  return ledgerPath(avatar, BANK)
}

export function storagePath(avatar: string): string {
  return ledgerPath(avatar, STORAGE)
}

export function routeOf(path: string, search: string): Route {
  const segments = path.split(SEPARATOR).filter((segment) => segment !== '')
  if (segments.length === 0 || onlyTheOverview(segments)) {
    return OVERVIEW_ROUTE
  }
  if (onlyTheAdminStatusPage(segments)) {
    return ADMIN_ROUTE
  }
  if (onlyTheStockPage(segments)) {
    return STOCK_ROUTE
  }
  if (onlyTheThresholdsPage(segments)) {
    return THRESHOLDS_ROUTE
  }
  if (onlyTheExplanationPage(segments)) {
    return EXPLANATION_ROUTE
  }
  if (onlyThePasswordPage(segments)) {
    return PASSWORD_ROUTE
  }

  return (
    ledgerRouteOf(segments, pageIn(search), sortIn(search)) ??
    unknownPathRoute(path)
  )
}

const OVERVIEW_ROUTE: Route = { accept: (visitor) => visitor.overview() }
const ADMIN_ROUTE: Route = { accept: (visitor) => visitor.admin() }
const STOCK_ROUTE: Route = { accept: (visitor) => visitor.stock() }
const THRESHOLDS_ROUTE: Route = { accept: (visitor) => visitor.thresholds() }
const PASSWORD_ROUTE: Route = { accept: (visitor) => visitor.password() }
const EXPLANATION_ROUTE: Route = {
  accept: (visitor) => visitor.explanation(),
}

function bankRoute(
  avatar: string,
  page: number,
  sort: LedgerSort | null,
): Route {
  return { accept: (visitor) => visitor.bank(avatar, page, sort) }
}

function storageRoute(
  avatar: string,
  page: number,
  sort: LedgerSort | null,
): Route {
  return { accept: (visitor) => visitor.storage(avatar, page, sort) }
}

function pageIn(search: string): number {
  const raw = new URLSearchParams(search).get(PAGE)
  if (raw === null) {
    return DEFAULT_PAGE
  }

  return raw.trim() === '' ? Number.NaN : Number(raw)
}

function sortIn(search: string): LedgerSort | null {
  const parameters = new URLSearchParams(search)
  const column = parameters.get(SORT)
  const direction = parameters.get(DIRECTION)
  if (column === null && direction === null) {
    return null
  }

  return {
    column: column ?? DEFAULT_SORT_COLUMN,
    direction: direction ?? DEFAULT_SORT_DIRECTION,
  }
}

function unknownPathRoute(path: string): Route {
  return { accept: (visitor) => visitor.unknownPath(path) }
}

function ledgerPath(avatar: string, view: string): string {
  return `${SEPARATOR}${AVATARS}${SEPARATOR}${encodeURIComponent(avatar)}${SEPARATOR}${view}`
}

function onlyTheOverview(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === OVERVIEW
}

function onlyTheAdminStatusPage(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === ADMIN
}

function onlyTheStockPage(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === STOCK
}

function onlyTheThresholdsPage(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === THRESHOLDS
}

function onlyTheExplanationPage(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === EXPLANATION
}

function onlyThePasswordPage(segments: readonly string[]): boolean {
  return segments.length === 1 && segments[0] === PASSWORD_SEGMENT
}

function ledgerRouteOf(
  segments: readonly string[],
  page: number,
  sort: LedgerSort | null,
): Route | null {
  if (segments.length !== LEDGER_SEGMENT_COUNT || segments[0] !== AVATARS) {
    return null
  }

  const avatar = decodedAvatar(segments[1])
  if (avatar === null) {
    return null
  }
  if (segments[2] === BANK) {
    return bankRoute(avatar, page, sort)
  }
  if (segments[2] === STORAGE) {
    return storageRoute(avatar, page, sort)
  }

  return null
}

function decodedAvatar(segment: string | undefined): string | null {
  if (segment === undefined || segment === '') {
    return null
  }

  try {
    return decodeURIComponent(segment)
  } catch {
    return null
  }
}
