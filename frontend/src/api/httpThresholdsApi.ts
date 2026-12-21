import type { ThresholdItem } from '../domain'

import { bodyOf, refuseUnlessOk } from './answers.ts'
import type { HttpGet } from './httpProtocolApi.ts'
import type { ThresholdsApi } from './thresholdsApi.ts'
import { thresholdOffersFrom } from './wire.ts'

export type HttpPut = (url: string, body: string) => Promise<Response>

const THRESHOLDS = '/api/v1/thresholds'

function settingOf(item: ThresholdItem, threshold: number | null): string {
  return JSON.stringify({
    item: item.item,
    ...(item.quality === null ? {} : { quality: item.quality }),
    ...(item.variant === null ? {} : { variant: item.variant }),
    threshold,
  })
}

export function httpThresholdsApi(get: HttpGet, put: HttpPut): ThresholdsApi {
  return {
    thresholds: async () =>
      thresholdOffersFrom(await bodyOf(await get(THRESHOLDS))),
    setThreshold: async (item, threshold) => {
      refuseUnlessOk(await put(THRESHOLDS, settingOf(item, threshold)))
    },
  }
}
