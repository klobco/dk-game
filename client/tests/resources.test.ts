import { describe, expect, it } from 'vitest'
import { canAfford, resourcesAfter } from '../app/utils/resources'

const rate = { timber: 60, stone: 30, ore: 0 }

describe('resourcesAfter', () => {
  it('adds production for the elapsed time', () => {
    expect(resourcesAfter({ timber: 0, stone: 0, ore: 0 }, rate, 1000, 30 * 60_000)).toEqual({ timber: 30, stone: 15, ore: 0 })
  })

  it('stops at storage capacity', () => {
    expect(resourcesAfter({ timber: 990, stone: 0, ore: 0 }, rate, 1000, 3_600_000).timber).toBe(1000)
  })

  it('keeps amounts already above capacity', () => {
    expect(resourcesAfter({ timber: 1500, stone: 0, ore: 0 }, rate, 1000, 3_600_000).timber).toBe(1500)
  })

  it('ignores negative time', () => {
    const base = { timber: 5, stone: 5, ore: 5 }
    expect(resourcesAfter(base, rate, 1000, -1000)).toEqual(base)
  })
})

describe('canAfford', () => {
  it('needs every resource', () => {
    expect(canAfford({ timber: 10, stone: 10, ore: 10 }, { timber: 10, stone: 10, ore: 10 })).toBe(true)
    expect(canAfford({ timber: 10, stone: 9, ore: 10 }, { timber: 10, stone: 10, ore: 10 })).toBe(false)
  })
})
