import { describe, expect, it } from 'vitest'
import en from '../i18n/locales/en.json'
import sk from '../i18n/locales/sk.json'
import cs from '../i18n/locales/cs.json'

function keys(obj: object, prefix = ''): string[] {
  return Object.entries(obj).flatMap(([k, v]) =>
    v && typeof v === 'object' ? keys(v, `${prefix}${k}.`) : [`${prefix}${k}`],
  )
}

describe('translations', () => {
  const english = keys(en).sort()

  it.each([
    ['sk', sk],
    ['cs', cs],
  ])('%s has exactly the same keys as English', (_code, messages) => {
    expect(keys(messages).sort()).toEqual(english)
  })

  it('has a name and description for every building the server knows', () => {
    const buildings = ['keep', 'sawmill', 'quarry', 'mine', 'storehouse', 'granary', 'barracks', 'rampart', 'stables']
    for (const b of buildings) {
      expect(english).toContain(`buildings.${b}.name`)
      expect(english).toContain(`buildings.${b}.description`)
    }
  })
})
