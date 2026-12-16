<script setup lang="ts">
import { stableComputed } from '~/utils/stable'
import { splitMovements } from '~/utils/movements'
import type { MovementView } from '~/utils/army'

// Village overview: armies on the way, as stacked sections (coming here from other villages, then
// this village's own commands), each shown only when it has something. A row opens MovementDialog.
const { t } = useI18n()
const { village, now, offset } = useVillageState()
const { label, arrival } = useMovementText()

const lists = computed(() => splitMovements(village.value?.movements ?? []))
const sections = computed(() => (['incoming', 'own'] as const)
  .map(key => ({ key, rows: lists.value[key], alarm: key === 'incoming' && lists.value.incoming.some(m => m.kind === 'attack') }))
  .filter(s => s.rows.length))
const selectedId = ref<number | null>(null)
// The dialog follows the live list, so it closes by itself when the army arrives.
const selected = computed(() => village.value?.movements.find(m => m.id === selectedId.value) ?? null)

// Arrival times only change when the day turns; stable, so the box doesn't re-render every second
// (the countdowns tick on their own in <Countdown>).
const arrivals = stableComputed(() => Object.fromEntries(
  (village.value?.movements ?? []).map(m => [m.id, arrival(m.arrivesAt, now.value, offset.value)])))

function kindClass(m: MovementView) {
  return m.direction === 'returning' ? 'return' : m.kind
}
</script>

<template>
  <div v-if="sections.length || selected" class="moves-stack">
    <OverviewBox v-for="s in sections" :id="`moves-${s.key}`" :key="s.key" :title="t(`overview.${s.key}`)" class="moves" :class="{ alarm: s.alarm }">
      <table class="moves-table">
        <thead>
          <tr>
            <th>{{ t(s.key === 'incoming' ? 'overview.arrivals' : 'overview.commands', { n: s.rows.length }) }}</th>
            <th>{{ t('overview.arrivalTime') }}</th>
            <th class="in">{{ t('overview.arrivesIn') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="m in s.rows" :key="m.id" :class="[kindClass(m), m.direction]">
            <td>
              <button type="button" class="link row-link" @click="selectedId = m.id">
                <span class="dot" :title="t(`army.kind.${kindClass(m)}`)" />{{ label(m) }}
              </button>
            </td>
            <td class="when">{{ arrivals[m.id] }}</td>
            <td class="in"><Countdown :to="m.arrivesAt" /></td>
          </tr>
        </tbody>
      </table>
    </OverviewBox>
    <MovementDialog v-if="selected" :movement="selected" @close="selectedId = null" />
  </div>
</template>

<style scoped>
.moves-stack { display: grid; gap: .5rem; }
.alarm :deep(.ov-head) { box-shadow: inset 3px 0 0 var(--danger); }
.alarm :deep(.ov-head h3) { color: var(--danger); }
.moves-table { width: 100%; border-collapse: collapse; font-size: .88rem; }
.moves-table th { text-align: left; padding: .2rem .4rem; background: var(--panel-2); border-bottom: 1px solid var(--line-strong); font-size: .82rem; }
.moves-table td { padding: .22rem .4rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.moves-table tbody tr:nth-child(even) { background: var(--row-alt); }
.moves-table tr:last-child td { border-bottom: 0; }
.in { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
.when { white-space: nowrap; font-variant-numeric: tabular-nums; }
.row-link { text-align: left; text-decoration: none; font-weight: 700; display: inline-flex; align-items: center; gap: .35rem; }
.dot { flex: none; width: .6rem; height: .6rem; border-radius: 50%; background: var(--line); }
.attack .dot { background: var(--accent); }
.incoming.attack .dot { background: var(--danger); }
.support .dot { background: #3f6a3a; }
.return .dot { background: #3f5f8a; }
@media (max-width: 520px) {
  .moves-table thead { display: none; }
  .moves-table tr { display: grid; grid-template-columns: 1fr auto; border-bottom: 1px solid var(--line); padding: .15rem 0; }
  .moves-table td { border: 0; padding: .05rem .4rem; }
  .moves-table td:first-child { grid-column: 1 / -1; }
}
</style>
