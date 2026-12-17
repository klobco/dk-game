import { describe, expect, it } from 'vitest'
import { freePopulation, lacksPopulation } from '../app/utils/village'

describe('population for the next building level', () => {
  const village = { population: { used: 90, cap: 100, buildings: 80, units: 10 } }

  it('counts free population after everything queued', () => {
    expect(freePopulation(village)).toBe(10)
    expect(freePopulation(null)).toBe(0)
  })

  it('marks a level short only when it needs more than is free', () => {
    expect(lacksPopulation(village, { nextPopulation: 10 })).toBe(false)
    expect(lacksPopulation(village, { nextPopulation: 11 })).toBe(true)
    expect(lacksPopulation(village, { nextPopulation: null })).toBe(false)
    expect(lacksPopulation(village, { nextPopulation: 0 })).toBe(false)
  })
})
