import type { Resources } from './resources'

export interface VillageRef {
  id: number
  name: string
  x: number
  y: number
  playerName: string | null
  playerId: number | null
}

export interface MovementView {
  id: number
  kind: 'attack' | 'support' | 'return' | 'trade' | 'trade_return'
  direction: 'outgoing' | 'returning' | 'incoming'
  from: VillageRef
  to: VillageRef
  departsAt: string
  arrivesAt: string
  units: Record<string, number> | null
  loot: Resources | null
}

export interface StationView {
  id: number
  village: VillageRef
  units: Record<string, number>
}

export interface UnitSpeed {
  key: string
  minutesPerTile: number
}

// Display only: the server computes the real arrival time the same way (slowest unit sets the pace).
export function travelSeconds(units: Record<string, number>, speeds: UnitSpeed[], distance: number): number {
  let slowest = 0
  for (const s of speeds) {
    if ((units[s.key] ?? 0) > 0) slowest = Math.max(slowest, s.minutesPerTile)
  }
  if (slowest === 0) return 0
  return Math.max(1, Math.round(slowest * 60 * distance))
}

export function totalUnits(units: Record<string, number> | null): number {
  return units ? Object.values(units).reduce((a, b) => a + b, 0) : 0
}
