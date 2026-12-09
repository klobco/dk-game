import { RESOURCE_KEYS, type Resources } from './resources'

export interface QueuedRecruit {
  id: number
  building: string
  unit: string
  count: number
  done: number
  perUnitMillis: number
  startsAt: string
  finishesAt: string
}

// Units of a batch finish one at a time, the same formula the server uses:
// ready = min(count, floor((serverNow - startsAt) / perUnitMillis)).
export function unitsReady(order: QueuedRecruit, serverNowMs: number): number {
  const elapsed = serverNowMs - Date.parse(order.startsAt)
  if (elapsed <= 0) return 0
  return Math.min(order.count, Math.floor(elapsed / order.perUnitMillis))
}

// Seconds until the next unit of a batch is ready, or 0 when the batch is done.
export function secondsToNextUnit(order: QueuedRecruit, serverNowMs: number): number {
  const ready = unitsReady(order, serverNowMs)
  if (ready >= order.count) return 0
  const next = Date.parse(order.startsAt) + (ready + 1) * order.perUnitMillis
  return Math.max(0, Math.ceil((next - serverNowMs) / 1000))
}

// Most units affordable with the resources and free population at hand.
export function maxRecruitable(have: Resources, unitCost: Resources, freePopulation: number, unitPopulation: number): number {
  let max = unitPopulation > 0 ? Math.floor(freePopulation / unitPopulation) : Number.MAX_SAFE_INTEGER
  for (const key of RESOURCE_KEYS) {
    if (unitCost[key] > 0) max = Math.min(max, Math.floor(have[key] / unitCost[key]))
  }
  return Math.max(0, max)
}
