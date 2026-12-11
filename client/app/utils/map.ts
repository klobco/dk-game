// Helpers for the map view. The server sends villages in a square around (x, y); the client places them.

export interface MapVillage {
  id: number
  x: number
  y: number
  name: string
  playerId: number | null
  playerName: string | null
  own: boolean
  abandoned: boolean
  points: number
  protectedPlayer: boolean
  bonus: string | null
  tribeId: number | null
  tribeTag: string | null
  relation: 'tribe' | 'ally' | 'nap' | 'enemy' | null
}

// Same formula as dk.game.rules.MapRules.distance on the server.
export function distance(x1: number, y1: number, x2: number, y2: number): number {
  return Math.hypot(x2 - x1, y2 - y1)
}

export function clampCoord(value: number, mapSize: number): number {
  if (!Number.isFinite(value)) return Math.floor(mapSize / 2)
  return Math.min(mapSize - 1, Math.max(0, Math.round(value)))
}

// Colours of villages on the map and the minimap. Kinds match the server's minimap codes (1 own, 2 other,
// 3 abandoned, 4 own tribe, 5 ally, 6 non-aggression pact, 7 enemy); `current` is the village the player is
// looking from.
export type VillageKind = 'current' | 'own' | 'tribe' | 'ally' | 'nap' | 'enemy' | 'other' | 'abandoned'

export const MAP_COLOURS: Record<VillageKind | 'highlight', string> = {
  highlight: '#ff3ec8',
  current: '#ffffff',
  own: '#f2c40c',
  tribe: '#2f6fe0',
  ally: '#33d1e8',
  nap: '#b25ce0',
  enemy: '#e8231a',
  other: '#8b3d0b',
  abandoned: '#9a9a9a',
}

export const MINIMAP_KINDS: Record<number, VillageKind> = { 1: 'own', 2: 'other', 3: 'abandoned', 4: 'tribe', 5: 'ally', 6: 'nap', 7: 'enemy' }

export function villageKind(v: Pick<MapVillage, 'id' | 'own' | 'abandoned'> & { relation?: MapVillage['relation'] }, currentId: number | null): VillageKind {
  if (currentId != null && v.id === currentId) return 'current'
  if (v.own) return 'own'
  if (v.abandoned) return 'abandoned'
  return v.relation ?? 'other'
}

// Purely decorative scenery for empty tiles. Derived from the coordinates only, so every player sees the
// same landscape; it has no effect on the game.
export type Scenery = 'forest' | 'lake' | null

export function scenery(x: number, y: number): Scenery {
  let h = (x * 374761393 + y * 668265263) | 0
  h = Math.imul(h ^ (h >>> 13), 1274126177)
  h = (h ^ (h >>> 16)) >>> 0
  const r = h % 1000
  if (r < 110) return 'forest'
  if (r < 125) return 'lake'
  return null
}

// The main map loads villages in square blocks so panning only fetches what comes into view.
export const BLOCK = 20

export function blockKey(bx: number, by: number) {
  return `${bx}:${by}`
}

// Blocks that cover the tiles from (x1, y1) to (x2, y2), inclusive.
export function blocksFor(x1: number, y1: number, x2: number, y2: number): { bx: number; by: number }[] {
  const out: { bx: number; by: number }[] = []
  for (let by = Math.floor(y1 / BLOCK); by <= Math.floor(y2 / BLOCK); by++) {
    for (let bx = Math.floor(x1 / BLOCK); bx <= Math.floor(x2 / BLOCK); bx++) out.push({ bx, by })
  }
  return out
}
