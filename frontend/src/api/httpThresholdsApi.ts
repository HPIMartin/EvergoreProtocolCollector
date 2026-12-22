import type { ThresholdItem } from '../domain'

import { bodyOf, refuseUnlessOk } from './answers.ts'
import type { HttpGet } from './httpProtocolApi.ts'
import type { ThresholdsApi } from './thresholdsApi.ts'
import { thresholdOffersFrom } from './wire.ts'

export type HttpPut = (url: string, body: string) => Promise<Response>

const THRESHOLDS = '/api/v1/thresholds'
const SHOWN = '/api/v1/thresholds/shown'

function itemOf(item: ThresholdItem): Record<string, number | string> {
  return {
    item: item.item,
    ...(item.quality === null ? {} : { quality: item.quality }),
    ...(item.variant === null ? {} : { variant: item.variant }),
  }
}

function settingOf(item: ThresholdItem, threshold: number | null): string {
  return JSON.stringify({ ...itemOf(item), threshold })
}

function choiceOf(item: ThresholdItem, shown: boolean): string {
  return JSON.stringify({ ...itemOf(item), shown })
}

export function httpThresholdsApi(get: HttpGet, put: HttpPut): ThresholdsApi {
  return {
    thresholds: async () =>
      thresholdOffersFrom(await bodyOf(await get(THRESHOLDS))),
    setThreshold: async (item, threshold) => {
      refuseUnlessOk(await put(THRESHOLDS, settingOf(item, threshold)))
    },
    setShown: async (item, shown) => {
      refuseUnlessOk(await put(SHOWN, choiceOf(item, shown)))
    },
  }
}
