import { describe, expect, it } from 'vitest'
import { manifestUrl, resolveIcon, type SkinManifest } from '../app/utils/skin'

const skins: Record<string, SkinManifest> = {
  default: { name: 'Default', icons: { 'building.keep': 'icons/keep.svg', 'resource.ore': 'icons/ore.svg' } },
  winter: { name: 'Winter', icons: { 'building.keep': 'keep-snow.png' } },
}

describe('resolveIcon', () => {
  it('uses the chosen skin when it has the key', () => {
    expect(resolveIcon('building.keep', 'winter', skins)).toBe('/skins/winter/keep-snow.png')
  })

  it('falls back to the default skin for keys the skin leaves out', () => {
    expect(resolveIcon('resource.ore', 'winter', skins)).toBe('/skins/default/icons/ore.svg')
  })

  it('falls back to the default skin when the chosen skin failed to load', () => {
    expect(resolveIcon('building.keep', 'broken', skins)).toBe('/skins/default/icons/keep.svg')
  })

  it('shows a placeholder for unknown keys', () => {
    expect(resolveIcon('unit.dragon', 'default', skins)).toBe('/skins/default/icons/missing.svg')
  })
})

describe('manifestUrl', () => {
  it('adds the build id so a new release skips the cached manifest', () => {
    expect(manifestUrl('default', 'abc 1')).toBe('/skins/default/manifest.json?v=abc%201')
    expect(manifestUrl('default')).toBe('/skins/default/manifest.json')
  })
})
