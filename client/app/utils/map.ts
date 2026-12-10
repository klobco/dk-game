// Helpers for the map view. The server sends villages in a square around (x, y); the client lays out the grid.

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
}

export interface MapTile {
  x: number
  y: number
  inside: boolean
  village: MapVillage | null
}

// Rows of tiles from top (smallest y) to bottom, each row left to right.
export function buildGrid(cx: number, cy: number, radius: number, mapSize: number, villages: MapVillage[]): MapTile[][] {
  const byPos = new Map(villages.map(v => [`${v.x}:${v.y}`, v]))
  const rows: MapTile[][] = []
  for (let y = cy - radius; y <= cy + radius; y++) {
    const row: MapTile[] = []
    for (let x = cx - radius; x <= cx + radius; x++) {
      const inside = x >= 0 && y >= 0 && x < mapSize && y < mapSize
      row.push({ x, y, inside, village: byPos.get(`${x}:${y}`) ?? null })
    }
    rows.push(row)
  }
  return rows
}

// Same formula as dk.game.rules.MapRules.distance on the server.
export function distance(x1: number, y1: number, x2: number, y2: number): number {
  return Math.hypot(x2 - x1, y2 - y1)
}

export function clampCoord(value: number, mapSize: number): number {
  if (!Number.isFinite(value)) return Math.floor(mapSize / 2)
  return Math.min(mapSize - 1, Math.max(0, Math.round(value)))
}
