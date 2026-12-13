<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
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

function kindClass(m: MovementView) {
  return m.direction === 'returning' ? 'return' : m.kind
}
</script>

<template>
  <div v-if="sections.length || selected" class="moves-stack">
    <section v-for="s in sections" :key="s.key" class="moves panel" :class="{ alarm: s.alarm }">
      <h3 class="moves-head">
        {{ t(`movement.tab.${s.key}`) }} <span class="count">{{ s.rows.length }}</span>
      </h3>
      <table class="moves-table">
        <thead>
          <tr>
            <th>{{ t('movement.command') }}</th>
            <th>{{ t('movement.arrival') }}</th>
            <th class="in">{{ t('movement.in') }}</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="m in s.rows" :key="m.id" :class="[kindClass(m), m.direction]">
            <td>
              <button type="button" class="link row-link" @click="selectedId = m.id">
                <span class="dot" :title="t(`army.kind.${kindClass(m)}`)" />{{ label(m) }}
              </button>
            </td>
            <td class="when">{{ arrival(m.arrivesAt, now, offset) }}</td>
            <td class="in">{{ formatDuration(secondsUntil(m.arrivesAt, now, offset)) }}</td>
          </tr>
        </tbody>
      </table>
    </section>
    <MovementDialog v-if="selected" :movement="selected" @close="selectedId = null" />
  </div>
</template>

<style scoped>
.moves-stack { display: grid; gap: .8rem; }
.moves { padding: 0 .85rem .3rem; overflow: hidden; }
.moves-head {
  display: flex; align-items: center; gap: .45rem; font-size: 1.02rem;
  margin: 0 -.85rem .1rem; padding: .5rem .85rem; background: var(--head); border-bottom: 1px solid var(--line);
}
.count { display: inline-block; min-width: 1.4rem; padding: 0 .35rem; border-radius: 1rem; background: var(--line); font-size: .8rem; text-align: center; font-family: var(--body-font); }
.alarm .count { background: var(--danger); color: #fff; }
.alarm .moves-head { box-shadow: inset 3px 0 0 var(--danger); }
.moves-table { width: 100%; border-collapse: separate; border-spacing: 0; }
.moves-table th { text-align: left; font-size: .75rem; padding: .35rem .3rem; border-bottom: 1px solid var(--line); }
.moves-table td { padding: .5rem .3rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.moves-table tr:last-child td { border-bottom: 0; }
.in { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
.when { white-space: nowrap; font-variant-numeric: tabular-nums; }
.row-link { text-align: left; text-decoration: none; font-weight: 600; display: inline-flex; align-items: center; gap: .4rem; }
.dot { flex: none; width: .7rem; height: .7rem; border-radius: 50%; background: var(--line); }
.attack .dot { background: var(--accent); }
.incoming.attack .dot { background: var(--danger); }
.support .dot { background: #3f6a3a; }
.return .dot { background: #3f5f8a; }
@media (max-width: 520px) {
  .moves-table thead { display: none; }
  .moves-table tr { display: grid; grid-template-columns: 1fr auto; border-bottom: 1px solid var(--line); padding: .2rem 0; }
  .moves-table td { border: 0; padding: .05rem .3rem; }
  .moves-table td:first-child { grid-column: 1 / -1; }
}
</style>
