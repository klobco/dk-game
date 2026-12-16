import { describe, expect, it } from 'vitest'
import { startEarly, takeEarly, villageIdOf } from '../app/utils/early'

describe('early requests', () => {
  it('hands out a started request once', async () => {
    startEarly('a', () => Promise.resolve(1), 1000)
    await expect(takeEarly<number>('a', 1500)).resolves.toBe(1)
    expect(takeEarly('a', 1600)).toBeUndefined()
  })

  it('does not hand out an old answer', () => {
    startEarly('b', () => Promise.resolve(2), 1000)
    expect(takeEarly('b', 12_000)).toBeUndefined()
  })

  it('keeps errors for whoever takes them', async () => {
    startEarly('c', () => Promise.reject(new Error('down')), 1000)
    await expect(takeEarly('c', 1000)).rejects.toThrow('down')
  })

  it('reads the village id from a village path', () => {
    expect(villageIdOf('/village/12')).toBe('12')
    expect(villageIdOf('/village/12/building/keep')).toBe('12')
    expect(villageIdOf('/village/abc')).toBeNull()
    expect(villageIdOf('/worlds')).toBeNull()
  })
})
