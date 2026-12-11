import { describe, expect, it } from 'vitest'
import { collectRefs, parseTags, quoteOf, wrapSelection } from '../app/utils/bbcode'

describe('message tags', () => {
  it('keeps plain text', () => {
    expect(parseTags('hello <b>world</b>')).toEqual([{ type: 'text', text: 'hello <b>world</b>' }])
  })

  it('parses styles, nested and case-insensitive', () => {
    expect(parseTags('a [B]bold [i]both[/i][/b] z')).toEqual([
      { type: 'text', text: 'a ' },
      { type: 'b', children: [{ type: 'text', text: 'bold ' }, { type: 'i', children: [{ type: 'text', text: 'both' }] }] },
      { type: 'text', text: ' z' },
    ])
  })

  it('parses value tags', () => {
    expect(parseTags('[coord]512|555[/coord][player] Martin [/player][tribe]KMEN[/tribe]')).toEqual([
      { type: 'coord', x: 512, y: 555 },
      { type: 'player', name: 'Martin' },
      { type: 'tribe', name: 'KMEN' },
    ])
    const token = 'a'.repeat(40)
    expect(parseTags(`[report]${token}[/report]`)).toEqual([{ type: 'report', token }])
  })

  it('leaves broken tags as text', () => {
    expect(parseTags('[coord]nope[/coord]')).toEqual([{ type: 'text', text: '[coord]nope[/coord]' }])
    expect(parseTags('[b]open')).toEqual([{ type: 'text', text: '[b]open' }])
    expect(parseTags('close[/i]')).toEqual([{ type: 'text', text: 'close[/i]' }])
    expect(parseTags('[report]javascript:alert(1)[/report]')).toEqual([{ type: 'text', text: '[report]javascript:alert(1)[/report]' }])
    expect(parseTags('[player]x')).toEqual([{ type: 'text', text: '[player]x' }])
  })

  it('parses quotes with an author', () => {
    expect(parseTags('[quote=Ann]hi [b]there[/b][/quote]ok')).toEqual([
      { type: 'quote', author: 'Ann', children: [{ type: 'text', text: 'hi ' }, { type: 'b', children: [{ type: 'text', text: 'there' }] }] },
      { type: 'text', text: 'ok' },
    ])
  })

  it('collects coordinates, players and tribes', () => {
    const trees = [parseTags('[coord]1|2[/coord] [b][player]Ann[/player][/b]'), parseTags('[coord]1|2[/coord] [tribe]IRON[/tribe]')]
    expect(collectRefs(trees)).toEqual({ coords: ['1|2'], players: ['Ann'], tribes: ['IRON'] })
  })

  it('wraps a selection', () => {
    expect(wrapSelection('say hi now', 4, 6, 'b')).toEqual({ text: 'say [b]hi[/b] now', cursor: 13 })
    expect(wrapSelection('ab', 1, 1, 'coord')).toEqual({ text: 'a[coord][/coord]b', cursor: 8 })
    expect(quoteOf('A]n', 'x')).toBe('[quote=An]x[/quote]\n')
  })
})
