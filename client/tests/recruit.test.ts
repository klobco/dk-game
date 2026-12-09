import { describe, expect, it } from 'vitest'
import { maxRecruitable, secondsToNextUnit, unitsReady, type QueuedRecruit } from '../app/utils/recruit'

const start = Date.parse('2027-01-01T12:00:00Z')
const batch: QueuedRecruit = {
  id: 1, building: 'barracks', unit: 'shieldbearer', count: 100, done: 0, perUnitMillis: 60_000,
  startsAt: '2027-01-01T12:00:00Z', finishesAt: '2027-01-01T13:40:00Z',
}

describe('recruiting', () => {
  it('finishes units one by one: 100 units of 1 minute give 9 after 9 minutes', () => {
    expect(unitsReady(batch, start)).toBe(0)
    expect(unitsReady(batch, start + 9 * 60_000)).toBe(9)
    expect(unitsReady(batch, start + 9 * 60_000 + 59_999)).toBe(9)
    expect(unitsReady(batch, start + 10 * 60_000)).toBe(10)
    expect(unitsReady(batch, start + 500 * 60_000)).toBe(100)
  })

  it('counts down to the next unit', () => {
    expect(secondsToNextUnit(batch, start + 9 * 60_000 + 15_000)).toBe(45)
    expect(secondsToNextUnit(batch, start + 100 * 60_000)).toBe(0)
  })

  it('limits the max by resources and population', () => {
    const cost = { timber: 45, stone: 35, ore: 15 }
    expect(maxRecruitable({ timber: 450, stone: 1000, ore: 1000 }, cost, 100, 1)).toBe(10)
    expect(maxRecruitable({ timber: 9000, stone: 9000, ore: 9000 }, cost, 7, 2)).toBe(3)
    expect(maxRecruitable({ timber: 0, stone: 0, ore: 0 }, cost, 7, 1)).toBe(0)
  })
})
