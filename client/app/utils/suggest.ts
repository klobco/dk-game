// Suggestions for text fields (GET /api/worlds/{id}/suggest).

export type SuggestKind = 'player' | 'village' | 'tribe'

export interface Suggestion {
  kind: SuggestKind
  id: number
  name: string
  tag: string | null
  x: number | null
  y: number | null
  playerId: number | null
  playerName: string | null
  bonus: string | null
}

/** The text a picked suggestion puts into a name field: tribes by tag, the rest by name. */
export function suggestText(s: Suggestion): string {
  return s.kind === 'tribe' ? (s.tag ?? s.name) : s.name
}

/** Splits "Anna, Bob, Ca" into the finished part "Anna, Bob, " and the name being typed "Ca". */
export function splitLast(value: string): { head: string; last: string } {
  const i = Math.max(value.lastIndexOf(','), value.lastIndexOf(';'))
  if (i < 0) return { head: '', last: value }
  const head = value.slice(0, i + 1)
  return { head: head.endsWith(' ') ? head : `${head} `, last: value.slice(i + 1) }
}

/** Reads "500|500", "500 500", "500,500" or "(500|500)" as coordinates. */
export function parseCoords(value: string): { x: number; y: number } | null {
  const m = value.trim().match(/^\(?\s*(\d{1,4})\s*[|,;: ]\s*(\d{1,4})\s*\)?$/)
  return m ? { x: Number(m[1]), y: Number(m[2]) } : null
}
