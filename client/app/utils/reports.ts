import type { Resources } from './resources'
import type { VillageRef } from './army'

export interface BattleReport {
  attacker: VillageRef
  defender: VillageRef
  attackerWon: boolean
  attackerSent: Record<string, number>
  attackerLost: Record<string, number>
  defenderUnits: Record<string, number> | null
  defenderLost: Record<string, number> | null
  loot: Resources
  carryCapacity: number
  rampartLevel: number
  siege: { rampartInBattle: number; rampartAfter: number; target: string | null; targetBefore: number; targetAfter: number } | null
  conquest?: { allegianceBefore: number; allegianceAfter: number; conquered: boolean } | null
}

export interface UnitsReport {
  from: VillageRef
  to: VillageRef
  units: Record<string, number>
}

export interface TradeReport {
  from: VillageRef
  to: VillageRef
  goods: Resources
  lost: Resources
}

export type BattleKind = 'attack_won' | 'attack_lost' | 'defense_won' | 'defense_lost'
export type DiplomacyKind = 'diplomacy_requested' | 'diplomacy_accepted' | 'diplomacy_declined' | 'diplomacy_ended'
export type ReportKind = BattleKind | 'support_arrived' | 'support_received' | 'trade_delivered' | 'trade_received' | DiplomacyKind

export interface ReportView {
  id: number
  kind: ReportKind
  happenedAt: string
  read: boolean
  data: any
  forwardedBy?: string | null
  hidden?: string[]
  important?: boolean
}

// Parts a player can hide before sharing or forwarding a report, by report type.
export function hideableParts(kind: string): string[] {
  if (BATTLE_KINDS.includes(kind)) return ['attackerUnits', 'attackerLosses', 'defenderUnits', 'defenderLosses', 'loot']
  if (kind.startsWith('support_')) return ['units']
  if (kind.startsWith('trade_')) return ['goods']
  return []
}

export const BATTLE_KINDS: string[] = ['attack_won', 'attack_lost', 'defense_won', 'defense_lost']

// Groups for the filter tabs on the report list.
export const REPORT_GROUPS: Record<string, string[]> = {
  attacks: ['attack_won', 'attack_lost'],
  defense: ['defense_won', 'defense_lost'],
  support: ['support_arrived', 'support_received'],
  trade: ['trade_delivered', 'trade_received'],
  tribe: ['diplomacy_requested', 'diplomacy_accepted', 'diplomacy_declined', 'diplomacy_ended'],
}

// Good news is green in the list, bad news red, the rest neutral.
export function reportTone(kind: string): 'good' | 'bad' | 'neutral' {
  if (kind === 'attack_won' || kind === 'defense_won') return 'good'
  if (kind === 'attack_lost' || kind === 'defense_lost' || kind === 'diplomacy_ended') return 'bad'
  if (kind === 'diplomacy_accepted') return 'good'
  return 'neutral'
}

// The villages a report title names: battles attacker and defender, other reports sender and receiver.
// Titles show each village's name with its coordinates, because names are not unique.
export function reportVillages(r: ReportView): { attacker: VillageRef | null; defender: VillageRef | null } {
  return { attacker: r.data.attacker ?? r.data.from ?? null, defender: r.data.defender ?? r.data.to ?? null }
}

// Rows for a unit table: every unit that took part, with sent and lost counts. Units missing from `order`
// (added to the game later) come last, so no unit is ever left out of a report.
export function unitRows(sent: Record<string, number> | null, lost: Record<string, number> | null, order: string[]) {
  if (!sent) return []
  const keys = [...order, ...Object.keys(sent).filter(k => !order.includes(k))]
  return keys
    .filter(key => (sent[key] ?? 0) > 0)
    .map(key => ({ key, sent: sent[key] ?? 0, lost: lost?.[key] ?? 0 }))
}

export const UNIT_ORDER = ['shieldbearer', 'pikeman', 'marauder', 'scout', 'outrider', 'warden', 'ram', 'trebuchet', 'envoy']
