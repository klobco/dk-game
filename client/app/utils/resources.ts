// Mirrors dk.game.rules.ResourceCalculator on the server so the counters tick smoothly between requests.
// The server stays the source of truth: every action re-reads the real amounts.

export interface Resources {
  timber: number
  stone: number
  ore: number
}

export const RESOURCE_KEYS = ['timber', 'stone', 'ore'] as const
export type ResourceKey = (typeof RESOURCE_KEYS)[number]

export function resourcesAfter(base: Resources, perHour: Resources, capacity: number, elapsedMs: number): Resources {
  if (elapsedMs <= 0) return { ...base }
  const hours = elapsedMs / 3_600_000
  const grow = (amount: number, rate: number) => (amount >= capacity ? amount : Math.min(capacity, amount + rate * hours))
  return {
    timber: grow(base.timber, perHour.timber),
    stone: grow(base.stone, perHour.stone),
    ore: grow(base.ore, perHour.ore),
  }
}

export function canAfford(have: Resources, cost: Resources): boolean {
  return have.timber >= cost.timber && have.stone >= cost.stone && have.ore >= cost.ore
}
