import { describe, expect, it } from 'vitest'
import { daysFrom, splitMovements, travelTable } from '../app/utils/movements'
import type { MovementView } from '../app/utils/army'

const ref = (id: number, x: number, y: number) => ({ id, name: `V${id}`, x, y, playerName: null, playerId: null })

function movement(id: number, kind: MovementView['kind'], direction: MovementView['direction'], arrivesAt: string): MovementView {
  return { id, kind, direction, from: ref(1, 0, 0), to: ref(2, 3, 4), departsAt: '2027-01-01T12:00:00Z', arrivesAt, units: null, loot: null }
}

describe('overview movements', () => {
  it('splits incoming armies from own ones, leaves merchants out and sorts by arrival', () => {
    const { incoming, own } = splitMovements([
      movement(1, 'attack', 'incoming', '2027-01-01T15:00:00Z'),
      movement(2, 'support', 'incoming', '2027-01-01T13:00:00Z'),
      movement(3, 'trade', 'incoming', '2027-01-01T13:00:00Z'),
      movement(4, 'attack', 'outgoing', '2027-01-01T14:00:00Z'),
      movement(5, 'return', 'returning', '2027-01-01T13:30:00Z'),
      movement(6, 'trade_return', 'returning', '2027-01-01T13:30:00Z'),
    ])
    expect(incoming.map(m => m.id)).toEqual([2, 1])
    expect(own.map(m => m.id)).toEqual([5, 4])
  })

  it('counts calendar days on the local clock', () => {
    const now = new Date(2027, 0, 1, 23, 30).getTime()
    expect(daysFrom(now, new Date(2027, 0, 1, 23, 59).getTime())).toBe(0)
    expect(daysFrom(now, new Date(2027, 0, 2, 0, 10).getTime())).toBe(1)
    expect(daysFrom(now, new Date(2027, 0, 4, 8, 0).getTime())).toBe(3)
  })

  it('marks the unit whose travel time equals the army\'s', () => {
    // Distance 5 tiles; 10 min/tile = 50 min.
    const m = { ...movement(1, 'attack', 'incoming', '2027-01-01T12:50:00Z') }
    const table = travelTable(m, [
      { key: 'scout', minutesPerTile: 4 },
      { key: 'spear', minutesPerTile: 10 },
      { key: 'ram', minutesPerTile: 15 },
    ])
    expect(table.map(r => [r.key, r.seconds, r.matches])).toEqual([
      ['scout', 1200, false],
      ['spear', 3000, true],
      ['ram', 4500, false],
    ])
  })
})
