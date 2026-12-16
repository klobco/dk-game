import { describe, expect, it } from 'vitest'
import { blocksFor, clampCoord, distance, scenery, sceneryIcon, villageKind, villageTier, type MapVillage } from '../app/utils/map'

const v: MapVillage = { id: 7, x: 10, y: 11, name: 'A', playerId: 1, playerName: 'P', own: true, abandoned: false, points: 60, protectedPlayer: false }

describe('map helpers', () => {
  it('colours villages by who owns them', () => {
    expect(villageKind(v, 7)).toBe('current')
    expect(villageKind(v, 8)).toBe('own')
    expect(villageKind({ ...v, own: false }, null)).toBe('other')
    expect(villageKind({ ...v, own: false, abandoned: true }, null)).toBe('abandoned')
    expect(villageKind({ ...v, own: false, relation: 'tribe' }, null)).toBe('tribe')
    expect(villageKind({ ...v, own: false, relation: 'enemy' }, null)).toBe('enemy')
    expect(villageKind({ ...v, relation: 'tribe' }, null)).toBe('own')
  })

  it('finds the blocks that cover an area', () => {
    expect(blocksFor(0, 0, 19, 19)).toEqual([{ bx: 0, by: 0 }])
    expect(blocksFor(15, 38, 25, 41)).toEqual([{ bx: 0, by: 1 }, { bx: 1, by: 1 }, { bx: 0, by: 2 }, { bx: 1, by: 2 }])
  })

  it('places the same scenery for everyone, on less than half the tiles', () => {
    expect(scenery(12, 34)).toBe(scenery(12, 34))
    let decorated = 0
    for (let x = 0; x < 100; x++) for (let y = 0; y < 100; y++) if (scenery(x, y)) decorated++
    expect(decorated).toBeGreaterThan(500)
    expect(decorated).toBeLessThan(4500)
  })

  it('clumps forests together and picks a picture variant', () => {
    let forest = 0
    let forestNextToForest = 0
    for (let x = 0; x < 100; x++) for (let y = 0; y < 100; y++) {
      if (scenery(x, y) !== 'forest') continue
      forest++
      if (scenery(x + 1, y) === 'forest' || scenery(x, y + 1) === 'forest' || scenery(x - 1, y) === 'forest' || scenery(x, y - 1) === 'forest') forestNextToForest++
    }
    expect(forestNextToForest / forest).toBeGreaterThan(0.8)
    expect(sceneryIcon('forest', 3, 4)).toMatch(/^map\.forest\.[123]$/)
    expect(sceneryIcon('lake', 3, 4)).toMatch(/^map\.lake\.[12]$/)
  })

  it('grows the village picture at 300, 1000, 3000, 6000, 9000 and 12000 points', () => {
    expect(villageTier(0)).toBe(1)
    expect(villageTier(299)).toBe(1)
    expect(villageTier(300)).toBe(2)
    expect(villageTier(999)).toBe(2)
    expect(villageTier(1000)).toBe(3)
    expect(villageTier(3000)).toBe(4)
    expect(villageTier(6000)).toBe(5)
    expect(villageTier(9000)).toBe(6)
    expect(villageTier(12000)).toBe(7)
    expect(villageTier(50000)).toBe(7)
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

import { unitRows } from '../app/utils/reports'

describe('report rows', () => {
  it('keeps units that are not in the order list', () => {
    expect(unitRows({ marauder: 3, catapult: 2 }, { catapult: 1 }, ['marauder']).map(r => r.key)).toEqual(['marauder', 'catapult'])
  })
})

import { tileWidthFor, villagePicture } from '../app/utils/map'

describe('map pictures', () => {
  it('picks a village picture by points, grey for unowned villages', () => {
    expect(villagePicture({ points: 60, abandoned: false })).toBe('map.village.1')
    expect(villagePicture({ points: 3000, abandoned: false })).toBe('map.village.4')
    expect(villagePicture({ points: 12000, abandoned: true })).toBe('map.barbarian.7')
  })

  it('uses smaller tiles on phones', () => {
    expect(tileWidthFor(390)).toBeLessThan(tileWidthFor(1000))
  })
})

import { continent } from '../app/utils/map'

describe('continents', () => {
  it('numbers 100 x 100 areas with the row first', () => {
    expect(continent(537, 548)).toBe('55')
    expect(continent(37, 248)).toBe('20')
  })
})
