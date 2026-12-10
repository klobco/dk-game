import { describe, expect, it } from 'vitest'
import { buildGrid, clampCoord, distance, type MapVillage } from '../app/utils/map'

const v: MapVillage = { id: 7, x: 10, y: 11, name: 'A', playerId: 1, playerName: 'P', own: true, abandoned: false, points: 60, protectedPlayer: false }

describe('map grid', () => {
  it('lays out a square around the centre with villages in place', () => {
    const rows = buildGrid(10, 10, 1, 500, [v])
    expect(rows).toHaveLength(3)
    expect(rows[0]!.map(t => t.x)).toEqual([9, 10, 11])
    expect(rows[0]![0]!.y).toBe(9)
    expect(rows[2]![1]!.village?.id).toBe(7)
    expect(rows[1]![1]!.village).toBeNull()
  })

  it('marks tiles outside the world', () => {
    const rows = buildGrid(0, 0, 1, 500, [])
    expect(rows[0]![0]!.inside).toBe(false)
    expect(rows[1]![1]!.inside).toBe(true)
  })

  it('measures and clamps', () => {
    expect(distance(0, 0, 3, 4)).toBe(5)
    expect(clampCoord(-5, 500)).toBe(0)
    expect(clampCoord(900, 500)).toBe(499)
    expect(clampCoord(Number.NaN, 500)).toBe(250)
  })
})

import { totalUnits, travelSeconds } from '../app/utils/army'

describe('army helpers', () => {
  it('uses the slowest unit for travel time', () => {
    const speeds = [{ key: 'scout', minutesPerTile: 9 }, { key: 'marauder', minutesPerTile: 18 }]
    expect(travelSeconds({ scout: 5 }, speeds, 2)).toBe(1080)
    expect(travelSeconds({ scout: 5, marauder: 1 }, speeds, 2)).toBe(2160)
    expect(travelSeconds({ scout: 0 }, speeds, 2)).toBe(0)
    expect(totalUnits({ a: 2, b: 3 })).toBe(5)
    expect(totalUnits(null)).toBe(0)
  })
})
