import type {
  Account,
  AdminStatus,
  AvatarSummary,
  BankEntry,
  CourseReading,
  GuildTotals,
  ListedCollection,
  Overview,
  Page,
  RoundTrip,
  RestockWarning,
  RoundTripAbstention,
  Stock,
  StockCourse,
  StockHolding,
  StorageEntry,
  Role,
  ThresholdOffer,
  TransferType,
} from '../domain'
import {
  isCollectionKind,
  isCollectionOutcome,
  isFailedStep,
  isRole,
  isThreshold,
  isTransferType,
} from '../domain'

import type { CollectionRefusalReason } from './apiErrors.ts'
import { MalformedResponse } from './apiErrors.ts'

export type WireObject = Record<string, unknown>

export function overviewFrom(body: unknown): Overview {
  const envelope = objectFrom(body)
  const page = pageFrom(envelope, summaryFrom)
  const totals = totalsFrom(envelope['totals'])
  if (totals.net !== null && page.items.some((item) => item.net === null)) {
    throw new MalformedResponse(
      'The API answered guild-wide sums beside a row without sums',
    )
  }
  if (
    totals.net === null &&
    page.items.length === page.totalCount &&
    page.items.every((item) => item.net !== null)
  ) {
    throw new MalformedResponse(
      'The API answered no guild-wide sums for a whole guild whose every row carries them',
    )
  }

  return {
    ...page,
    totals,
  }
}

function totalsFrom(value: unknown): GuildTotals {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    throw new MalformedResponse(
      'The API answered an envelope without guild-wide totals',
    )
  }
  const totals = value as WireObject

  const sums = sumsFrom(totals)
  const figures = {
    donation: optionalNumberFrom(totals, 'donation'),
    craftSubsidy: optionalNumberFrom(totals, 'craftSubsidy'),
    balance: optionalNumberFrom(totals, 'balance'),
    storageValue: optionalNumberFrom(totals, 'storageValue'),
    huntDays: optionalQuantityFrom(totals, 'huntDays'),
  }
  refuseFiguresWithoutSums(sums, figures)

  return {
    ...sums,
    ...figures,
    containsStaleSums: booleanFrom(totals, 'containsStaleSums'),
  }
}

export function accountsFrom(body: unknown): Account[] {
  if (!Array.isArray(body)) {
    throw new MalformedResponse('The API answered accounts that are no array')
  }

  return body.map(accountFrom)
}

export function issuedPasswordFrom(body: unknown): string {
  return stringFrom(objectFrom(body), 'password')
}

export function collectionRefusalFrom(body: unknown): CollectionRefusalReason {
  const reason = stringFrom(objectFrom(body), 'refusal')
  if (reason !== 'running' && reason !== 'too-early') {
    throw new MalformedResponse(
      'The API refused a start with a reason the contract does not name',
    )
  }

  return reason
}

function accountFrom(item: unknown): Account {
  const account = objectFrom(item)

  return {
    name: stringFrom(account, 'name'),
    role: roleFrom(account, 'role'),
    own: booleanFrom(account, 'own'),
    rests: booleanFrom(account, 'rests'),
    lastLogin: optionalInstantFrom(account, 'lastLogin'),
  }
}

function roleFrom(source: WireObject, field: string): Role {
  const value = source[field]
  if (!isRole(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} that is none of member, trader or admin`,
    )
  }

  return value
}

const STADTLAGER = 'stadtlager'
const GILDENLAGER = 'gildenlager'

interface WireHolding {
  readonly storage: string
  readonly holding: StockHolding
}

export function stockFrom(body: unknown): Stock {
  const envelope = objectFrom(body)
  const holdings = arrayFrom(envelope, 'holdings', holdingFrom)

  return {
    readAt: instantFrom(envelope, 'readAt'),
    gildenkasse: numberFrom(envelope, 'gildenkasse'),
    stadtlager: holdingsIn(holdings, STADTLAGER),
    gildenlager: holdingsIn(holdings, GILDENLAGER),
  }
}

export function restockWarningsFrom(body: unknown): RestockWarning[] {
  return arrayFrom(objectFrom(body), 'warnings', restockWarningFrom)
}

export function stockCourseFrom(body: unknown): StockCourse {
  const envelope = objectFrom(body)
  const readings = arrayFrom(envelope, 'readings', courseReadingFrom)
  if (readings.length === 0) {
    throw new MalformedResponse('The API answered a course without a reading')
  }

  return { recentFrom: instantFrom(envelope, 'recentFrom'), readings }
}

function courseReadingFrom(item: unknown): CourseReading {
  const reading = objectFrom(item)

  return {
    readAt: instantFrom(reading, 'readAt'),
    stadtlager: quantityFrom(reading, 'stadtlager'),
    gildenlager: quantityFrom(reading, 'gildenlager'),
  }
}

function restockWarningFrom(item: unknown): RestockWarning {
  const warning = objectFrom(item)

  return {
    item: stringFrom(warning, 'item'),
    quality:
      warning['quality'] === undefined ? null : numberFrom(warning, 'quality'),
    variant:
      warning['variant'] === undefined ? null : stringFrom(warning, 'variant'),
    quantity: quantityFrom(warning, 'quantity'),
    threshold: thresholdFrom(warning, 'threshold'),
  }
}

function quantityFrom(source: WireObject, field: string): number {
  const value = source[field]
  if (typeof value !== 'number' || !Number.isInteger(value) || value < 0) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not a whole number of at least 0`,
    )
  }

  return value
}

function optionalQuantityFrom(
  source: WireObject,
  field: string,
): number | null {
  return source[field] === null ? null : quantityFrom(source, field)
}

export function thresholdOffersFrom(body: unknown): ThresholdOffer[] {
  return itemsFrom(objectFrom(body)).map(thresholdOfferFrom)
}

function thresholdOfferFrom(item: unknown): ThresholdOffer {
  const offer = objectFrom(item)

  return {
    item: stringFrom(offer, 'item'),
    quality:
      offer['quality'] === undefined ? null : numberFrom(offer, 'quality'),
    variant:
      offer['variant'] === undefined ? null : stringFrom(offer, 'variant'),
    threshold: optionalThresholdFrom(offer, 'threshold'),
    shown: optionalBooleanFrom(offer, 'shown'),
  }
}

function thresholdFrom(source: WireObject, field: string): number {
  const value = source[field]
  if (typeof value !== 'number' || !isThreshold(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not a whole number from 1 to 1,000,000`,
    )
  }

  return value
}

function optionalThresholdFrom(
  source: WireObject,
  field: string,
): number | null {
  return source[field] === null ? null : thresholdFrom(source, field)
}

export function lastStockFailureFrom(body: unknown): Date | null {
  return optionalInstantFrom(objectFrom(body), 'failedAt')
}

function holdingsIn(
  holdings: readonly WireHolding[],
  storage: string,
): StockHolding[] {
  return holdings
    .filter((wire) => wire.storage === storage)
    .map((wire) => wire.holding)
}

function holdingFrom(item: unknown): WireHolding {
  const holding = objectFrom(item)
  const storage = stringFrom(holding, 'storage')
  if (storage !== STADTLAGER && storage !== GILDENLAGER) {
    throw new MalformedResponse(
      'The API answered a holding of a storage the contract does not name',
    )
  }

  return {
    storage,
    holding: {
      item: stringFrom(holding, 'item'),
      quality:
        holding['quality'] === undefined
          ? null
          : numberFrom(holding, 'quality'),
      variant:
        holding['variant'] === undefined
          ? null
          : stringFrom(holding, 'variant'),
      quantity: numberFrom(holding, 'quantity'),
      category:
        holding['category'] === undefined
          ? null
          : stringFrom(holding, 'category'),
      shown: booleanFrom(holding, 'shown'),
    },
  }
}

export function adminStatusFrom(body: unknown): AdminStatus {
  const envelope = objectFrom(body)

  return {
    lastUpdated: optionalInstantFrom(envelope, 'lastUpdated'),
    lastSuccessfulScrape: optionalInstantFrom(envelope, 'lastSuccessfulScrape'),
    lastScrapeFailure: optionalInstantFrom(envelope, 'lastScrapeFailure'),
    lastSuccessfulRecompute: optionalInstantFrom(
      envelope,
      'lastSuccessfulRecompute',
    ),
    lastRecomputeFailure: optionalInstantFrom(envelope, 'lastRecomputeFailure'),
    lastStockReadingFailure: optionalInstantFrom(
      envelope,
      'lastStockReadingFailure',
    ),
    unknownItemNames: stringArrayFrom(envelope, 'unknownItemNames'),
    failedAvatarNames: stringArrayFrom(envelope, 'failedAvatarNames'),
    roundTrips: arrayFrom(envelope, 'roundTrips', roundTripFrom),
    roundTripAbstentions: arrayFrom(
      envelope,
      'roundTripAbstentions',
      roundTripAbstentionFrom,
    ),
    collectionRunningSince: optionalInstantFrom(
      envelope,
      'collectionRunningSince',
    ),
    nextCollectionFrom: optionalInstantFrom(envelope, 'nextCollectionFrom'),
    collections: arrayFrom(envelope, 'collections', collectionFrom),
  }
}

function collectionFrom(item: unknown): ListedCollection {
  const collection = objectFrom(item)

  return {
    startedAt: instantFrom(collection, 'startedAt'),
    kind: closedFrom(collection, 'kind', isCollectionKind),
    endedAt: optionalInstantFrom(collection, 'endedAt'),
    outcome: closedFrom(collection, 'outcome', isCollectionOutcome),
    failedSteps: arrayFrom(collection, 'failedSteps', (step) => {
      if (!isFailedStep(step)) {
        throw new MalformedResponse(
          'The API answered a failed step the contract does not name',
        )
      }

      return step
    }),
    bankAdded: optionalCountFrom(collection, 'bankAdded'),
    storageAdded: optionalCountFrom(collection, 'storageAdded'),
  }
}

function closedFrom<V>(
  source: WireObject,
  field: string,
  isMember: (value: unknown) => value is V,
): V {
  const value = source[field]
  if (!isMember(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} the contract does not name`,
    )
  }

  return value
}

function optionalCountFrom(source: WireObject, field: string): number | null {
  const count = optionalNumberFrom(source, field)
  if (count !== null && (!Number.isInteger(count) || count < 0)) {
    throw new MalformedResponse(
      `The API answered a ${field} that is no count of movements`,
    )
  }

  return count
}

function roundTripFrom(item: unknown): RoundTrip {
  const roundTrip = objectFrom(item)
  const quantity = numberFrom(roundTrip, 'quantity')
  if (quantity <= 0) {
    throw new MalformedResponse(
      `The API answered a round trip of ${quantity} pieces`,
    )
  }

  return {
    avatar: stringFrom(roundTrip, 'avatar'),
    item: stringFrom(roundTrip, 'item'),
    quantity,
  }
}

function roundTripAbstentionFrom(item: unknown): RoundTripAbstention {
  const abstention = objectFrom(item)

  return {
    avatar: stringFrom(abstention, 'avatar'),
    item: stringFrom(abstention, 'item'),
  }
}

export function arrayFrom<E>(
  source: WireObject,
  field: string,
  itemFrom: (item: unknown) => E,
): E[] {
  const value = source[field]
  if (!Array.isArray(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not an array`,
    )
  }

  return value.map(itemFrom)
}

function stringArrayFrom(source: WireObject, field: string): string[] {
  const value = source[field]
  if (
    !Array.isArray(value) ||
    value.some((entry) => typeof entry !== 'string')
  ) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not an array of strings`,
    )
  }

  return value
}

export function bankPageFrom(body: unknown): Page<BankEntry> {
  return pageFrom(objectFrom(body), bankEntryFrom)
}

export function storagePageFrom(body: unknown): Page<StorageEntry> {
  return pageFrom(objectFrom(body), storageEntryFrom)
}

function pageFrom<E>(
  envelope: WireObject,
  itemFrom: (item: unknown) => E,
): Page<E> {
  return {
    page: numberFrom(envelope, 'page'),
    size: numberFrom(envelope, 'size'),
    totalCount: numberFrom(envelope, 'totalCount'),
    items: itemsFrom(envelope).map(itemFrom),
  }
}

function summaryFrom(item: unknown): AvatarSummary {
  const summary = objectFrom(item)
  const sums = sumsFrom(summary)
  const figures = {
    donation: optionalNumberFrom(summary, 'donation'),
    craftSubsidy: optionalNumberFrom(summary, 'craftSubsidy'),
    balance: optionalNumberFrom(summary, 'balance'),
    huntDays: optionalQuantityFrom(summary, 'huntDays'),
  }
  refuseFiguresWithoutSums(sums, figures)

  return {
    avatar: stringFrom(summary, 'avatar'),
    ...sums,
    ...figures,
    lastBankActivity: optionalInstantFrom(summary, 'lastBankActivity'),
    lastStorageActivity: optionalInstantFrom(summary, 'lastStorageActivity'),
    staleSumsFrom: optionalInstantFrom(summary, 'staleSumsFrom'),
    active: booleanFrom(summary, 'active'),
  }
}

interface Sums {
  readonly bankWithdrawn: number | null
  readonly bankDeposited: number | null
  readonly storageWithdrawn: number | null
  readonly storageDeposited: number | null
  readonly net: number | null
}

const SUM_FIELDS = [
  'bankWithdrawn',
  'bankDeposited',
  'storageWithdrawn',
  'storageDeposited',
  'net',
] as const

function sumsFrom(source: WireObject): Sums {
  const absent = SUM_FIELDS.filter((field) => source[field] === null)
  if (absent.length === SUM_FIELDS.length) {
    return {
      bankWithdrawn: null,
      bankDeposited: null,
      storageWithdrawn: null,
      storageDeposited: null,
      net: null,
    }
  }
  if (absent.length > 0) {
    throw new MalformedResponse(
      `The API answered a row without its ${absent.join(', ')} but with its other sums`,
    )
  }

  return {
    bankWithdrawn: numberFrom(source, 'bankWithdrawn'),
    bankDeposited: numberFrom(source, 'bankDeposited'),
    storageWithdrawn: numberFrom(source, 'storageWithdrawn'),
    storageDeposited: numberFrom(source, 'storageDeposited'),
    net: numberFrom(source, 'net'),
  }
}

function refuseFiguresWithoutSums(
  sums: Sums,
  figures: Record<string, number | null>,
): void {
  if (sums.net !== null) {
    return
  }
  const present = Object.keys(figures).filter(
    (field) => figures[field] !== null,
  )
  if (present.length > 0) {
    throw new MalformedResponse(
      `The API answered a row without sums but with its ${present.join(', ')}`,
    )
  }
}

function bankEntryFrom(item: unknown): BankEntry {
  const entry = objectFrom(item)

  return {
    timestamp: instantFrom(entry, 'timestamp'),
    avatar: stringFrom(entry, 'avatar'),
    amount: numberFrom(entry, 'amount'),
    transferType: transferTypeFrom(entry, 'transferType'),
  }
}

function storageEntryFrom(item: unknown): StorageEntry {
  const entry = objectFrom(item)

  return {
    timestamp: instantFrom(entry, 'timestamp'),
    avatar: stringFrom(entry, 'avatar'),
    quantity: numberFrom(entry, 'quantity'),
    name: stringFrom(entry, 'name'),
    quality: numberFrom(entry, 'quality'),
    transferType: transferTypeFrom(entry, 'transferType'),
  }
}

export function objectFrom(value: unknown): WireObject {
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    throw new MalformedResponse(
      'The API answered something that is not an object',
    )
  }

  return value as WireObject
}

function itemsFrom(envelope: WireObject): unknown[] {
  const items = envelope['items']
  if (!Array.isArray(items)) {
    throw new MalformedResponse(
      'The API answered an envelope without an items array',
    )
  }

  return items
}

function numberFrom(source: WireObject, field: string): number {
  const value = source[field]
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not a number`,
    )
  }

  return value
}

function booleanFrom(source: WireObject, field: string): boolean {
  const value = source[field]
  if (typeof value !== 'boolean') {
    throw new MalformedResponse(
      `The API answered a ${field} that is not a boolean`,
    )
  }

  return value
}

function optionalBooleanFrom(
  source: WireObject,
  field: string,
): boolean | null {
  return source[field] === null ? null : booleanFrom(source, field)
}

export function stringFrom(source: WireObject, field: string): string {
  const value = source[field]
  if (typeof value !== 'string') {
    throw new MalformedResponse(
      `The API answered a ${field} that is not a string`,
    )
  }

  return value
}

function instantFrom(source: WireObject, field: string): Date {
  const instant = new Date(stringFrom(source, field))
  if (Number.isNaN(instant.getTime())) {
    throw new MalformedResponse(
      `The API answered a ${field} that is not an instant`,
    )
  }

  return instant
}

export function optionalInstantFrom(
  source: WireObject,
  field: string,
): Date | null {
  return source[field] === null ? null : instantFrom(source, field)
}

function optionalNumberFrom(source: WireObject, field: string): number | null {
  return source[field] === null ? null : numberFrom(source, field)
}

function transferTypeFrom(source: WireObject, field: string): TransferType {
  const value = source[field]
  if (!isTransferType(value)) {
    throw new MalformedResponse(
      `The API answered a ${field} the contract does not name`,
    )
  }

  return value
}
