// Types and helpers for the admin portal.

export interface WorldSettings {
  name: string
  speed: number
  unitSpeed: number
  recruitSpeed: number
  buildSpeed: number
  productionSpeed: number
  traderSpeed: number
  researchSpeed: number
  allegianceSpeed: number
  crownCost: number
  buildCost: number
  unitCost: number
  storageCapacity: number
  beginnerProtectionHours: number
  mapSize: number
  configVersion: string
  openForJoin: boolean
  startsAt: string
  endsAt: string | null
  barbarianDensity: number
  bonusDensity: number
  npcGrowthSpeed: number
  npcMaxPoints: number
}

export interface AdminWorld {
  id: number
  settings: WorldSettings
  stats: { players: number; villages: number; abandoned: number; bonus: number }
  purgedAt?: string | null
}

export interface AccountRow {
  id: number
  email: string
  role: 'PLAYER' | 'ADMIN'
  createdAt: string
  banned: boolean
  bannedUntil: string | null
  banReason: string | null
  locale: string
  playerNames: string[]
}

export interface PlayerRow {
  id: number
  accountId: number
  accountEmail: string
  worldId: number
  worldName: string
  name: string
  villages: number
  points: number
  createdAt: string
  protectedUntil: string | null
}

export interface LogEntry {
  id: number
  adminId: number
  adminEmail: string
  action: string
  targetType: string
  targetId: number | null
  details: string
  at: string
}

/** Multipliers on the balance data, in the order the form shows them. */
export const MULTIPLIERS = [
  'speed', 'unitSpeed', 'recruitSpeed', 'buildSpeed', 'productionSpeed', 'traderSpeed', 'researchSpeed',
  'allegianceSpeed', 'crownCost', 'buildCost', 'unitCost', 'storageCapacity',
] as const

export function newWorld(version: string, now = new Date()): WorldSettings {
  return {
    name: '', speed: 1, unitSpeed: 1, recruitSpeed: 1, buildSpeed: 1, productionSpeed: 1, traderSpeed: 1,
    researchSpeed: 1, allegianceSpeed: 1, crownCost: 1, buildCost: 1, unitCost: 1, storageCapacity: 1,
    beginnerProtectionHours: 72, mapSize: 500,
    configVersion: version, openForJoin: true, startsAt: now.toISOString(), endsAt: null,
    barbarianDensity: 0.4, bonusDensity: 0.08, npcGrowthSpeed: 1, npcMaxPoints: 2500,
  }
}

/** ISO time to the value of an <input type="datetime-local"> (local time, minutes). */
export function toLocalInput(iso: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

export function fromLocalInput(value: string): string | null {
  return value ? new Date(value).toISOString() : null
}

/** How many villages a density (percent of the map's tiles) gives on a map of the given size. */
export function npcCount(density: number, mapSize: number): number {
  return Math.round(mapSize * mapSize * (density || 0) / 100)
}
