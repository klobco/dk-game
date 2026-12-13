<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { travelTable } from '~/utils/movements'
import type { MovementView } from '~/utils/army'

// Details of one army on the way, opened from the village overview: who sends it where, when it arrives,
// what it carries and, for armies coming here, how long each unit needs for the way (the slowest sets the pace).
const props = defineProps<{ movement: MovementView }>()
const emit = defineEmits<{ close: [] }>()
const { t } = useI18n()
const { village, now, offset } = useVillageState()
const { label, arrival, villageName } = useMovementText()
const dialog = ref<HTMLDialogElement | null>(null)

onMounted(() => dialog.value?.showModal())

const m = computed(() => props.movement)
const base = computed(() => `/village/${village.value?.id}`)
const units = computed(() => Object.entries(m.value.units ?? {}).filter(([, c]) => c > 0))
// Only for armies whose units are hidden (attacks coming here): the travel time still tells their slowest unit.
const travel = computed(() => (m.value.direction === 'incoming' && !m.value.units ? travelTable(m.value, village.value?.units ?? []) : []))

const supportRequest = computed(() => {
  const coord = (v: { x: number; y: number }) => `[coord]${v.x}|${v.y}[/coord]`
  const from = m.value.from
  return {
    path: `${base.value}/messages/new`,
    query: {
      subject: t('movement.requestSubject', { village: villageName(m.value.to) }),
      body: t('movement.requestBody', {
        village: coord(m.value.to),
        player: from.playerName ? `[player]${from.playerName}[/player]` : '---',
        from: coord(from),
        time: arrival(m.value.arrivesAt, now.value, offset.value),
      }),
    },
  }
})

// A click on the dark backdrop (the dialog element itself, outside its content) closes it.
function backdrop(e: MouseEvent) {
  if (e.target === dialog.value) dialog.value?.close()
}
</script>

<template>
  <dialog ref="dialog" class="game-dialog move-dialog" :class="[m.direction, m.kind]" @close="emit('close')" @click="backdrop">
    <div class="inner">
      <header class="dialog-head">
        <span class="kind-dot" aria-hidden="true" />
        <h2>{{ label(m) }}</h2>
        <button type="button" class="dialog-close" :aria-label="t('movement.close')" @click="dialog?.close()">✕</button>
      </header>
      <table class="facts">
        <tbody>
          <tr>
            <th rowspan="2">{{ t('movement.origin') }}</th>
            <td>{{ t('movement.player') }}</td>
            <td><PlayerLink :name="m.from.playerName" :id="m.from.playerId" /></td>
          </tr>
          <tr>
            <td>{{ t('movement.village') }}</td>
            <td><VillageLink :name="m.from.name" :x="m.from.x" :y="m.from.y" /></td>
          </tr>
          <tr>
            <th rowspan="2">{{ t('movement.target') }}</th>
            <td>{{ t('movement.player') }}</td>
            <td><PlayerLink :name="m.to.playerName" :id="m.to.playerId" /></td>
          </tr>
          <tr>
            <td>{{ t('movement.village') }}</td>
            <td><VillageLink :name="m.to.name" :x="m.to.x" :y="m.to.y" /></td>
          </tr>
          <tr>
            <th colspan="2">{{ t('movement.departed') }}</th>
            <td>{{ arrival(m.departsAt, now, offset) }}</td>
          </tr>
          <tr>
            <th colspan="2">{{ t('movement.arrival') }}</th>
            <td>{{ arrival(m.arrivesAt, now, offset) }}</td>
          </tr>
          <tr>
            <th colspan="2">{{ t('movement.in') }}</th>
            <td class="countdown">{{ formatDuration(secondsUntil(m.arrivesAt, now, offset)) }}</td>
          </tr>
        </tbody>
      </table>

      <section v-if="units.length || m.loot" class="block">
        <h3>{{ t('movement.army') }}</h3>
        <p class="chips">
          <span v-for="[key, count] in units" :key="key" class="chip">
            <GameIcon :name="`unit.${key}`" :size="24" :label="t(`units.${key}.name`)" /> {{ count }}
          </span>
        </p>
        <p v-if="m.loot" class="chips">
          {{ t('army.loot') }}:
          <span v-for="r in (['timber', 'stone', 'ore'] as const)" :key="r" class="chip">
            <GameIcon :name="`resource.${r}`" :size="22" /> {{ m.loot[r] }}
          </span>
        </p>
      </section>

      <section v-if="travel.length" class="block">
        <h3>{{ t('movement.travelTimes') }}</h3>
        <p class="muted hint">{{ t('movement.travelHint') }}</p>
        <table class="travel">
          <tbody>
            <tr v-for="row in travel" :key="row.key" :class="{ match: row.matches }">
              <td><span class="unit"><GameIcon :name="`unit.${row.key}`" :size="22" /> {{ t(`units.${row.key}.name`) }}</span></td>
              <td class="countdown">{{ formatDuration(row.seconds) }} <span v-if="row.matches" class="mark">◀</span></td>
            </tr>
          </tbody>
        </table>
      </section>

      <nav class="links">
        <template v-if="m.direction === 'incoming' && m.kind === 'attack'">
          <NuxtLink :to="supportRequest">{{ t('movement.requestSupport') }}</NuxtLink>
          <NuxtLink :to="`${base}/building/rampart`">{{ t('buildings.rampart.name') }}</NuxtLink>
        </template>
        <NuxtLink v-if="m.direction === 'incoming'" :to="{ path: `${base}/send`, query: { x: m.from.x, y: m.from.y } }">{{ t('movement.sendTo', { village: villageName(m.from) }) }}</NuxtLink>
        <NuxtLink :to="`${base}/troops`">{{ t('movement.allMovements') }}</NuxtLink>
      </nav>
    </div>
  </dialog>
</template>

<style scoped>
.move-dialog { width: min(32rem, calc(100vw - 1.5rem)); }
.inner { padding: 0 0 1rem; }
.kind-dot { flex: none; width: .75rem; height: .75rem; border-radius: 50%; background: var(--accent); box-shadow: 0 0 0 3px rgba(255, 255, 255, .6); }
.incoming.attack .kind-dot { background: var(--danger); }
.support .kind-dot { background: #3f6a3a; }
.returning .kind-dot { background: #3f5f8a; }
.facts, .travel {
  width: calc(100% - 2rem); margin: 1rem 1rem 0; border-collapse: separate; border-spacing: 0; background: var(--panel);
  border: 1px solid var(--line); border-radius: var(--radius-sm); overflow: hidden; box-shadow: var(--shadow-sm);
}
.facts th, .facts td, .travel td { padding: .45rem .7rem; border: 0; border-bottom: 1px solid var(--line); text-align: left; vertical-align: middle; }
.facts tr:last-child > *, .travel tr:last-child > * { border-bottom: 0; }
.facts th { font-weight: 700; white-space: nowrap; background: rgba(239, 225, 191, .45); border-right: 1px solid var(--line); }
.facts td:first-of-type:not(:last-child) { color: var(--muted); font-size: .9rem; }
.countdown { font-variant-numeric: tabular-nums; font-weight: 700; }
.block { margin: 1rem 1rem 0; }
.block h3 { font-size: .98rem; margin: 0 0 .4rem; }
.block .travel { width: 100%; margin: 0; }
.hint { margin: 0 0 .4rem; font-size: .88rem; }
.chips { display: flex; flex-wrap: wrap; gap: .4rem; align-items: center; margin: .25rem 0; }
.chip {
  display: inline-flex; align-items: center; gap: .25rem; padding: .15rem .55rem .15rem .3rem; border-radius: 999px;
  background: var(--panel); border: 1px solid var(--line); font-weight: 700; font-variant-numeric: tabular-nums;
}
.travel tr.match { background: #f3dfa6; font-weight: 700; }
.travel .unit { display: inline-flex; align-items: center; gap: .3rem; }
.mark { color: var(--danger); }
.links { display: flex; flex-wrap: wrap; gap: .45rem; margin: 1rem 1rem 0; }
.links a {
  font-weight: 600; text-decoration: none; padding: .35rem .75rem; border-radius: 999px; background: var(--panel);
  border: 1px solid var(--line); box-shadow: var(--shadow-sm); font-size: .92rem;
}
.links a:hover { border-color: var(--line-strong); background: #fffaf0; }
</style>
