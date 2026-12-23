import type { Ledger, Page, StockItem } from '../domain'
import { entriesOf, unknownAvatar } from '../domain'

import { bodyOf, jsonOf, refuseUnlessOk } from './answers.ts'
import { CollectionRefused, NoSuchPage } from './apiErrors.ts'
import type { LedgerSort } from './ledgerSort.ts'
import type { PageWindow } from './pageWindow.ts'
import type { ProtocolApi } from './protocolApi.ts'
import { usageFrom } from './usageWire.ts'
import {
  accountsFrom,
  adminStatusFrom,
  bankPageFrom,
  collectionRefusalFrom,
  issuedPasswordFrom,
  lastStockFailureFrom,
  overviewFrom,
  restockWarningsFrom,
  stockCourseFrom,
  stockFrom,
  storagePageFrom,
} from './wire.ts'

export type HttpGet = (url: string) => Promise<Response>

export type HttpPost = (url: string, body: string) => Promise<Response>

const AVATARS = '/api/v1/avatars'
const STOCK = '/api/v1/stock'
const LAST_STOCK_FAILURE = '/api/v1/stock/last-failure'
const STOCK_WARNINGS = '/api/v1/stock/warnings'
const STOCK_COURSE = '/api/v1/stock/course'
const ADMIN_STATUS = '/api/v1/admin/status'
const ADMIN_ACCOUNTS = '/api/v1/admin/accounts'
const ADMIN_USAGE = '/api/v1/admin/usage'
const ADMIN_COLLECTION = '/api/v1/admin/collection'
const USAGE_EVENTS = '/api/v1/usage/events'
const BAD_REQUEST = 400
const NOT_FOUND = 404
const CONFLICT = 409

function courseUrlOf(item: StockItem): string {
  const parameters = [`item=${encodeURIComponent(item.item)}`]
  if (item.quality !== null) {
    parameters.push(`quality=${String(item.quality)}`)
  }
  if (item.variant !== null) {
    parameters.push(`variant=${encodeURIComponent(item.variant)}`)
  }

  return `${STOCK_COURSE}?${parameters.join('&')}`
}

function sendWithoutWaiting(post: HttpPost, url: string, body: string): void {
  new Promise<Response>((sent) => {
    sent(post(url, body))
  }).catch(() => undefined)
}

export function httpProtocolApi(get: HttpGet, post: HttpPost): ProtocolApi {
  function urlOf(
    path: string,
    window: PageWindow,
    sort: LedgerSort | null = null,
  ): string {
    const parameters = new URLSearchParams()
    parameters.set('page', String(window.page))
    parameters.set('size', String(window.size))
    if (sort !== null) {
      parameters.set('sort', sort.column)
      parameters.set('direction', sort.direction)
    }

    return `${AVATARS}${path}?${parameters.toString()}`
  }

  async function ledgerOf<E>(
    view: string,
    avatar: string,
    window: PageWindow,
    sort: LedgerSort | null,
    pageFrom: (body: unknown) => Page<E>,
  ): Promise<Ledger<E>> {
    const path = `/${encodeURIComponent(avatar)}/${view}`
    const response = await get(urlOf(path, window, sort))
    if (response.status === NOT_FOUND) {
      return unknownAvatar<E>(avatar)
    }
    if (response.status === BAD_REQUEST) {
      throw new NoSuchPage()
    }

    return entriesOf(pageFrom(await bodyOf(response)))
  }

  return {
    overview: async (window) =>
      overviewFrom(await bodyOf(await get(urlOf('', window)))),
    stock: async () => {
      const [newest, failure, warned] = await Promise.all([
        get(STOCK),
        get(LAST_STOCK_FAILURE),
        get(STOCK_WARNINGS),
      ])
      const lastFailure = lastStockFailureFrom(await bodyOf(failure))
      const warnings = restockWarningsFrom(await bodyOf(warned))
      if (newest.status === NOT_FOUND) {
        return { stock: null, lastFailure, warnings }
      }

      return { stock: stockFrom(await bodyOf(newest)), lastFailure, warnings }
    },
    stockCourse: async (item) =>
      stockCourseFrom(await bodyOf(await get(courseUrlOf(item)))),
    adminStatus: async () =>
      adminStatusFrom(await bodyOf(await get(ADMIN_STATUS))),
    adminAccounts: async () =>
      accountsFrom(await bodyOf(await get(ADMIN_ACCOUNTS))),
    adminUsage: async () => usageFrom(await bodyOf(await get(ADMIN_USAGE))),
    resetPassword: async (name) =>
      issuedPasswordFrom(
        await bodyOf(
          await post(`${ADMIN_ACCOUNTS}/${encodeURIComponent(name)}/reset`, ''),
        ),
      ),
    setRole: async (name, role) => {
      refuseUnlessOk(
        await post(
          `${ADMIN_ACCOUNTS}/${encodeURIComponent(name)}/role`,
          JSON.stringify({ role }),
        ),
      )
    },
    startCollection: async () => {
      const response = await post(ADMIN_COLLECTION, '')
      if (response.status === CONFLICT) {
        throw new CollectionRefused(
          collectionRefusalFrom(await jsonOf(response)),
        )
      }
      refuseUnlessOk(response)
    },
    report: (report) => {
      sendWithoutWaiting(post, USAGE_EVENTS, JSON.stringify(report))
    },
    bankEntries: (avatar, window, sort = null) =>
      ledgerOf('bank', avatar, window, sort, bankPageFrom),
    storageEntries: (avatar, window, sort = null) =>
      ledgerOf('storage', avatar, window, sort, storagePageFrom),
  }
}
