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

export interface ReportView {
  id: number
  kind: 'attack_won' | 'attack_lost' | 'defense_won' | 'defense_lost'
  happenedAt: string
  read: boolean
  data: BattleReport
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
