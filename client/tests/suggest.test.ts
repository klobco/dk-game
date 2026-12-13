import { describe, expect, it } from 'vitest'
import { parseCoords, splitLast, suggestText, type Suggestion } from '../app/utils/suggest'

const base: Suggestion = { kind: 'player', id: 1, name: 'Anna', tag: null, x: null, y: null, playerId: 1, playerName: 'Anna', bonus: null }

describe('suggest helpers', () => {
  it('splits the name being typed from the finished ones', () => {
    expect(splitLast('Ann')).toEqual({ head: '', last: 'Ann' })
    expect(splitLast('Anna, Bo')).toEqual({ head: 'Anna, ', last: ' Bo' })
    expect(splitLast('Anna;Bo')).toEqual({ head: 'Anna; ', last: 'Bo' })
  })

  it('reads coordinates in several forms', () => {
    expect(parseCoords('500|501')).toEqual({ x: 500, y: 501 })
    expect(parseCoords(' (12 | 7) ')).toEqual({ x: 12, y: 7 })
    expect(parseCoords('12,7')).toEqual({ x: 12, y: 7 })
    expect(parseCoords('Anna')).toBeNull()
    expect(parseCoords('500|')).toBeNull()
  })

  it('fills tribes by tag and others by name', () => {
    expect(suggestText(base)).toBe('Anna')
    expect(suggestText({ ...base, kind: 'tribe', name: 'Wolves', tag: 'WLF' })).toBe('WLF')
  })
})
