import { describe, expect, it } from 'vitest'
import { BUILDING_ORDER } from '../app/utils/village'
import { readFileSync } from 'node:fs'
import { SCENE_SPOTS, levelScale, sceneKey, sceneStage, spriteBox, stageCount, wallKind } from '../app/utils/scene'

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
    expect(wallKind(9)).toBe('palisade')
    expect(wallKind(10)).toBe('stone')
  })

  it('places pictures in percent of the scene', () => {
    const box = spriteBox('keep', 30, 30)
    expect(box.left).toBe(50)
    expect(box.width).toBeCloseTo((200 * 1.3 / 1200) * 100)
    expect(spriteBox('unknown', 1, 1).left).toBe(50)
  })

  it('changes the picture every 5 levels', () => {
    expect(sceneStage(1, 30)).toBe(1)
    expect(sceneStage(4, 30)).toBe(1)
    expect(sceneStage(5, 30)).toBe(2)
    expect(sceneStage(14, 30)).toBe(3)
    expect(sceneStage(25, 30)).toBe(6)
    expect(sceneStage(30, 30)).toBe(6)
    expect(sceneStage(15, 15)).toBe(4)
    expect(sceneStage(1, 1)).toBe(1)
    expect(sceneKey('keep', 0, 30)).toBe('scene.site')
    expect(sceneKey('keep', 12, 30)).toBe('scene.keep.3')
  })

  it('has a picture for every stage in the default skin', () => {
    const manifest = JSON.parse(readFileSync(new URL('../public/skins/default/manifest.json', import.meta.url), 'utf8'))
    const balance = JSON.parse(readFileSync(new URL('../../server/rules/src/main/resources/balance/default.json', import.meta.url), 'utf8'))
    for (const [key, b] of Object.entries<{ maxLevel: number }>(balance.buildings)) {
      for (let s = 1; s <= stageCount(b.maxLevel); s++) expect(manifest.icons[`scene.${key}.${s}`], `${key} ${s}`).toBeDefined()
    }
  })
})
