<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { splitMovements } from '~/utils/movements'
import type { MovementView } from '~/utils/army'

// Village overview: armies on the way, in two tabs (coming here from other villages / this village's own).
// A row opens MovementDialog with the details.
const { t } = useI18n()
const { village, now, offset } = useVillageState()
const { label, arrival } = useMovementText()

const lists = computed(() => splitMovements(village.value?.movements ?? []))
const tab = ref<'incoming' | 'own'>(lists.value.incoming.length || !lists.value.own.length ? 'incoming' : 'own')
const rows = computed(() => lists.value[tab.value])
const selectedId = ref<number | null>(null)
// The dialog follows the live list, so it closes by itself when the army arrives.
const selected = computed(() => village.value?.movements.find(m => m.id === selectedId.value) ?? null)

function kindClass(m: MovementView) {
  return m.direction === 'returning' ? 'return' : m.kind
}
</script>

<template>
  <section class="moves panel">
    <div class="tabs" role="tablist">
      <button
        v-for="key in (['incoming', 'own'] as const)"
        :key="key"
        type="button"
        role="tab"
        class="tab"
        :class="{ active: tab === key, alarm: key === 'incoming' && lists.incoming.some(m => m.kind === 'attack') }"
        :aria-selected="tab === key"
        @click="tab = key"
      >
        {{ t(`movement.tab.${key}`) }} <span class="count">{{ lists[key].length }}</span>
      </button>
    </div>
    <p v-if="!rows.length" class="muted empty">{{ t(`movement.empty.${tab}`) }}</p>
    <table v-else class="moves-table">
      <thead>
        <tr>
          <th>{{ t('movement.command') }}</th>
          <th>{{ t('movement.arrival') }}</th>
          <th class="in">{{ t('movement.in') }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="m in rows" :key="m.id" :class="[kindClass(m), m.direction]">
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
    <MovementDialog v-if="selected" :movement="selected" @close="selectedId = null" />
  </section>
</template>

<style scoped>
.moves { padding-bottom: .4rem; }
.tabs { display: flex; margin: 0 -.7rem .35rem; background: linear-gradient(#e3cb98, #d4b57a); border-bottom: 1px solid var(--frame); }
.tab {
  flex: 1; background: none; border: 0; border-right: 1px solid var(--frame); border-radius: 0; box-shadow: none; text-shadow: none;
  color: var(--ink); padding: .35rem .7rem; text-align: left;
}
.tab:last-child { border-right: 0; }
.tab.active { background: var(--panel); margin-bottom: -1px; }
.count { display: inline-block; min-width: 1.3rem; padding: 0 .3rem; border-radius: 1rem; background: var(--line); font-size: .8rem; text-align: center; }
.tab.alarm .count { background: var(--danger); color: #fff; }
.empty { margin: .3rem 0; }
.moves-table { width: 100%; border-collapse: collapse; }
.moves-table th { text-align: left; font-size: .85rem; padding: .15rem .3rem; border-bottom: 1px solid var(--line); }
.moves-table td { padding: .25rem .3rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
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
