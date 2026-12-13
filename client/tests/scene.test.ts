import { describe, expect, it } from 'vitest'
import { BUILDING_ORDER } from '../app/utils/village'
import { SCENE_SPOTS, levelScale, spriteBox, wallKind } from '../app/utils/scene'

describe('village scene', () => {
  it('has a spot for every building', () => {
    for (const key of BUILDING_ORDER) expect(SCENE_SPOTS[key], key).toBeDefined()
  })

  it('grows buildings with their level up to full size', () => {
    expect(levelScale(0, 30)).toBe(0.75)
    expect(levelScale(1, 30)).toBeCloseTo(0.82)
    expect(levelScale(10, 30)).toBeGreaterThan(levelScale(5, 30))
    expect(levelScale(18, 30)).toBe(1)
    expect(levelScale(30, 30)).toBe(1)
    expect(levelScale(1, 1)).toBeCloseTo(0.82)
  })

  it('picks the wall from the rampart level', () => {
    expect(wallKind(0)).toBe('none')
    expect(wallKind(1)).toBe('palisade')
    expect(wallKind(7)).toBe('palisade')
    expect(wallKind(8)).toBe('stone')
  })

  it('places pictures in percent of the scene', () => {
    const box = spriteBox('keep', 30, 30)
    expect(box.left).toBe(50)
    expect(box.width).toBeCloseTo((200 * 1.3 / 1200) * 100)
    expect(spriteBox('unknown', 1, 1).left).toBe(50)
  })
})
