// The village picture on the overview: where each building stands and how big it is drawn.
// Coordinates are in the scene art's canvas (SCENE_WIDTH x SCENE_HEIGHT); x/y is the point the building stands on.
// Inner spots must match INNER_SPOTS in scripts/scene-art.mjs, which draws the paths leading to them.

export const SCENE_WIDTH = 1200
export const SCENE_HEIGHT = 780
/** Width of a building picture at scale 1, in scene units. Pictures are 240 x 200 with the ground point at (120, 182). */
export const SPRITE_WIDTH = 200
export const SPRITE_ASPECT = 200 / 240
export const SPRITE_ANCHOR_Y = 182 / 200

/** badge: where the level badge sits, as a fraction of the picture's height from its top (default .3). */
export interface SceneSpot { x: number; y: number; scale: number; badge?: number }

export const SCENE_SPOTS: Record<string, SceneSpot> = {
  keep: { x: 600, y: 290, scale: 1.3 },
  storehouse: { x: 405, y: 282, scale: 1 },
  smithy: { x: 795, y: 268, scale: 0.95 },
  barracks: { x: 345, y: 432, scale: 1 },
  stables: { x: 850, y: 412, scale: 1 },
  workshop: { x: 405, y: 582, scale: 0.95 },
  market: { x: 650, y: 556, scale: 0.9 },
  manor: { x: 830, y: 560, scale: 1 },
  rampart: { x: 600, y: 690, scale: 1.1, badge: 0.55 },
  sawmill: { x: 115, y: 345, scale: 1 },
  quarry: { x: 170, y: 572, scale: 1 },
  mine: { x: 1075, y: 650, scale: 1 },
  granary: { x: 1075, y: 215, scale: 1 },
}

const FALLBACK_SPOT: SceneSpot = { x: 600, y: 440, scale: 0.8 }

export function spotOf(key: string): SceneSpot {
  return SCENE_SPOTS[key] ?? FALLBACK_SPOT
}

/**
 * Buildings grow on the picture as they level up: 82% of full size at level 1, full size from 60% of the
 * top level on. An unbuilt building shows an empty plot at 75%.
 */
export function levelScale(level: number, maxLevel: number): number {
  if (level <= 0) return 0.75
  const top = Math.max(1, maxLevel * 0.6)
  return 0.82 + 0.18 * Math.min(1, (level - 1) / Math.max(1, top - 1))
}

/** The wall around the village follows the Rampart: none, a wooden palisade, then stone from level 10 (stage 3). */
export const STONE_WALL_LEVEL = 10
export function wallKind(rampartLevel: number): 'none' | 'palisade' | 'stone' {
  if (rampartLevel <= 0) return 'none'
  return rampartLevel >= STONE_WALL_LEVEL ? 'stone' : 'palisade'
}

/** A building gets a new picture every STAGE_LEVELS levels: levels 1-4 = stage 1, 5-9 = stage 2, ... */
export const STAGE_LEVELS = 5
export const MAX_STAGE = 6
/** How many pictures a building has: one per started block of 5 levels of its top level, at most MAX_STAGE. */
export function stageCount(maxLevel: number): number {
  return Math.max(1, Math.min(MAX_STAGE, 1 + Math.floor(maxLevel / STAGE_LEVELS)))
}
export function sceneStage(level: number, maxLevel: number): number {
  return Math.max(1, Math.min(stageCount(maxLevel), 1 + Math.floor(level / STAGE_LEVELS)))
}
/** Skin key of a building's picture: its stage picture, or the empty plot before it is built. */
export function sceneKey(key: string, level: number, maxLevel: number): string {
  return level > 0 ? `scene.${key}.${sceneStage(level, maxLevel)}` : 'scene.site'
}

/** Position and size of a building picture in percent of the scene, ready for CSS. */
export function spriteBox(key: string, level: number, maxLevel: number) {
  const spot = spotOf(key)
  const width = SPRITE_WIDTH * spot.scale * levelScale(level, maxLevel)
  return {
    left: (spot.x / SCENE_WIDTH) * 100,
    top: (spot.y / SCENE_HEIGHT) * 100,
    width: (width / SCENE_WIDTH) * 100,
    z: Math.round(spot.y),
    // on an empty plot the badge sits on the plot itself
    badge: (level > 0 ? spot.badge ?? 0.3 : 0.72) * 100,
  }
}
