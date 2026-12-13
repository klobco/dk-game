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
  // Totals for the hover card; null for unowned villages (and missing from older servers).
  playerPoints?: number | null
  playerVillages?: number | null
  tribeName?: string | null
  tribePoints?: number | null
}

/** Continent number of a tile: 100 x 100 areas, row digit first (tile 537|548 is on 55, 37|248 on 20). */
export function continent(x: number, y: number): string {
  return `${Math.floor(y / 100)}${Math.floor(x / 100)}`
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
// same landscape; it has no effect on the game. Forests follow a smooth noise so they grow in clumps that join
// into woods; groves, lakes and rocks are scattered.
export type Scenery = 'forest' | 'grove' | 'lake' | 'rocks' | null

function hash(x: number, y: number, salt = 0): number {
  let h = (x * 374761393 + y * 668265263 + salt * 2246822519) | 0
  h = Math.imul(h ^ (h >>> 13), 1274126177)
  h = (h ^ (h >>> 16)) >>> 0
  return h / 4294967296
}

// Value noise: random values on a coarse lattice, blended smoothly between its points.
function noise(x: number, y: number, cell: number, salt: number): number {
  const gx = Math.floor(x / cell)
  const gy = Math.floor(y / cell)
  const fx = x / cell - gx
  const fy = y / cell - gy
  const sx = fx * fx * (3 - 2 * fx)
  const sy = fy * fy * (3 - 2 * fy)
  const top = hash(gx, gy, salt) * (1 - sx) + hash(gx + 1, gy, salt) * sx
  const bottom = hash(gx, gy + 1, salt) * (1 - sx) + hash(gx + 1, gy + 1, salt) * sx
  return top * (1 - sy) + bottom * sy
}

export function scenery(x: number, y: number): Scenery {
  const wood = noise(x, y, 5, 1) * 0.65 + noise(x, y, 2, 2) * 0.35
  const r = hash(x, y)
  if (wood > 0.68 && r < 0.85) return 'forest'
  if (wood > 0.58 && r < 0.3) return 'grove'
  if (r < 0.02) return 'grove'
  if (r > 0.99) return 'lake'
  if (r > 0.98) return 'rocks'
  return null
}

const SCENERY_VARIANTS: Record<Exclude<Scenery, null>, number> = { forest: 3, grove: 3, lake: 2, rocks: 2 }

/** Skin key of the picture for a scenery tile; neighbours get different variants of the same kind. */
export function sceneryIcon(kind: Exclude<Scenery, null>, x: number, y: number): string {
  return `map.${kind}.${1 + Math.floor(hash(x, y, 3) * SCENERY_VARIANTS[kind])}`
}

// Villages look bigger on the map as they gain points: tier 1 below the first limit, tier 7 from the last.
export const VILLAGE_TIERS = [300, 1000, 3000, 6000, 9000, 12000]

export function villageTier(points: number): number {
  let tier = 1
  for (const limit of VILLAGE_TIERS) if (points >= limit) tier++
  return tier
}

/** Skin key of a village's picture: grows with points; unowned villages have a weathered look. */
export function villagePicture(v: Pick<MapVillage, 'points' | 'abandoned'>): string {
  return `map.${v.abandoned ? 'barbarian' : 'village'}.${villageTier(v.points)}`
}

// Map tiles are wider than tall, like a landscape seen at a slight angle. Map pictures (scripts/map-art.mjs)
// cover 1.5 x 1.5 tiles centred on their tile, so trees and walls can reach a little over the edges.
export const MAP_TILE_RATIO = 1.4
export const PICTURE_SCALE = 1.5

/** Tile width for a map viewport of this width (CSS pixels). */
export function tileWidthFor(viewportWidth: number): number {
  return viewportWidth < 500 ? 48 : 56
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
