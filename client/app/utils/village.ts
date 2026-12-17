import type { Resources } from './resources'
import type { QueuedRecruit } from './recruit'
import type { MovementView, StationView } from './army'
import type { Unit } from '~/components/RecruitPanel.vue'

export interface Building {
  key: string
  level: number
  queuedLevel: number
  maxLevel: number
  nextCost: Resources | null
  /** Extra population the next upgrade uses (null when maxed). */
  nextPopulation: number | null
  nextBuildSeconds: number | null
  missingRequirements: { building: string; level: number }[]
  blockedBy: string | null
}

export interface QueuedBuild {
  id: number
  building: string
  targetLevel: number
  startsAt: string
  finishesAt: string
}

export interface VillageView {
  id: number
  worldId: number
  playerId: number | null
  name: string
  x: number
  y: number
  resources: Resources
  productionPerHour: Resources
  storageCapacity: number
  population: { used: number; cap: number; buildings: number; units: number }
  buildings: Building[]
  buildQueue: QueuedBuild[]
  buildQueueSize: number
  units: Unit[]
  recruitQueue: QueuedRecruit[]
  movements: MovementView[]
  stationedHere: StationView[]
  stationedAway: StationView[]
  unreadReports: number
  unreadMessages: number
  tribeNotices: number
  protectedUntil: string | null
  points: number
  allegiance: number
  bonus: string | null
  serverTime: string
}

export interface BuildingDetail {
  key: string
  level: number
  queuedLevel: number
  maxLevel: number
  effect: 'production_per_hour' | 'storage_capacity' | 'population_cap' | 'build_time_percent' | 'training_time_percent' | 'defense_bonus_percent' | 'research_time_percent' | 'merchants'
  currentValue: number
  next: { level: number; value: number; cost: Resources; buildSeconds: number; population: number } | null
}

// Buildings that train units, and which building trains which unit, follow the server's balance data
// (each unit carries its building); this list only fixes the order of the building menu.
export const BUILDING_ORDER = ['keep', 'barracks', 'stables', 'workshop', 'smithy', 'market', 'manor', 'rampart', 'sawmill', 'quarry', 'mine', 'storehouse', 'granary']

// Seconds until a resource reaches the storage limit, or null when it does not grow or is already full.
export function secondsUntilFull(amount: number, perHour: number, capacity: number): number | null {
  if (amount >= capacity) return 0
  if (perHour <= 0) return null
  return Math.ceil(((capacity - amount) / perHour) * 3600)
}

/** Free population after everything queued, the same number the server checks a new build order against. */
export function freePopulation(village: Pick<VillageView, 'population'> | null | undefined): number {
  return village ? village.population.cap - village.population.used : 0
}

/** True when the village can't feed the people the building's next level needs. */
export function lacksPopulation(village: Pick<VillageView, 'population'> | null | undefined, b: Pick<Building, 'nextPopulation'>): boolean {
  return !!village && !!b.nextPopulation && b.nextPopulation > freePopulation(village)
}
