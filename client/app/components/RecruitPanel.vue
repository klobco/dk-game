<script setup lang="ts">
import { RESOURCE_KEYS, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { maxRecruitable, secondsToNextUnit, unitsReady, type QueuedRecruit } from '~/utils/recruit'

export interface Unit {
  key: string
  building: string
  requiredLevel: number
  home: number
  training: number
  cost: Resources
  population: number
  recruitMillis: number | null
  unitClass: string
  attack: number
  defenseInfantry: number
  defenseCavalry: number
  minutesPerTile: number
  carry: number
  techLevel: number
  blockedBy: string | null
}

// Training in one building (Barracks or Stables): its queue, the units it can train and those it can't yet.
const props = defineProps<{ building: string }>()
const { t, locale } = useI18n()
const { village, current, serverNow, offset, busy, act } = useVillageState()

const counts = reactive<Record<string, number | null>>({})

const units = computed(() => (village.value?.units ?? []).filter(u => u.building === props.building))
const available = computed(() => units.value.filter(u => !u.blockedBy))
const locked = computed(() => units.value.filter(u => u.blockedBy))
const queue = computed(() => (village.value?.recruitQueue ?? []).filter(o => o.building === props.building))
const freePopulation = computed(() => (village.value ? village.value.population.cap - village.value.population.used : 0))

// Units that finished since the last server response are already usable; count them as at home right away.
function homeNow(u: Unit) {
  return u.home + (village.value?.recruitQueue ?? [])
    .filter(o => o.unit === u.key)
    .reduce((sum, o) => sum + unitsReady(o, serverNow.value) - o.done, 0)
}

function totalNow(u: Unit) {
  return u.home + u.training
}

function max(u: Unit) {
  return current.value ? maxRecruitable(current.value, u.cost, freePopulation.value, u.population) : 0
}

function canRecruit(u: Unit) {
  const n = counts[u.key] ?? 0
  return !busy.value && n >= 1 && n <= max(u)
}

async function recruit(u: Unit) {
  const n = counts[u.key] ?? 0
  if (await act('/recruit', { method: 'POST', body: { unit: u.key, count: n } })) counts[u.key] = null
}

function cancel(order: QueuedRecruit) {
  return act(`/recruit/${order.id}`, { method: 'DELETE' })
}

function isLast(order: QueuedRecruit) {
  return !queue.value.some(o => Date.parse(o.finishesAt) > Date.parse(order.finishesAt))
}

function finishClock(order: QueuedRecruit) {
  return new Date(Date.parse(order.finishesAt) - offset.value).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })
}
</script>

<template>
  <section v-if="queue.length" class="queue">
    <h2>{{ t('village.recruitQueue') }}</h2>
    <ol>
      <li v-for="order in queue" :key="order.id" class="queue-item">
        <GameIcon :name="`unit.${order.unit}`" :size="24" />
        <span>{{ t(`units.${order.unit}.name`) }} · {{ t('village.readyOf', { done: unitsReady(order, serverNow), count: order.count }) }}</span>
        <strong v-if="unitsReady(order, serverNow) < order.count">{{ t('village.nextUnit', { time: formatDuration(secondsToNextUnit(order, serverNow)) }) }}</strong>
        <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
        <button v-if="isLast(order)" type="button" class="secondary" :disabled="busy" @click="cancel(order)">{{ t('village.cancel') }}</button>
      </li>
    </ol>
  </section>

  <section v-if="available.length" class="recruit">
    <h2>{{ t('village.recruit') }}</h2>
    <ul class="units">
      <li v-for="u in available" :key="u.key" class="unit">
        <GameIcon :name="`unit.${u.key}`" :size="40" />
        <div class="unit-body">
          <h3>
            {{ t(`units.${u.key}.name`) }}
            <small class="muted">{{ t('village.homeTotal', { home: homeNow(u), total: totalNow(u) }) }}</small>
            <small v-if="u.techLevel > 1" class="tech">{{ t('village.techLevel', { level: u.techLevel }) }}</small>
          </h3>
          <p class="muted desc">{{ t(`units.${u.key}.description`) }}</p>
          <p class="stats">
            <span :title="t('village.stats.attack')">⚔ {{ u.attack }}</span>
            <span :title="t('village.stats.defenseInfantry')">🛡 {{ u.defenseInfantry }}</span>
            <span :title="t('village.stats.defenseCavalry')">🐎 {{ u.defenseCavalry }}</span>
            <span :title="t('village.stats.speed')">👣 {{ Math.round(u.minutesPerTile * 10) / 10 }}</span>
            <span :title="t('village.stats.carry')">🎒 {{ u.carry }}</span>
          </p>
          <div v-if="current" class="cost">
            <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: current[key] < u.cost[key] }">
              <GameIcon :name="`resource.${key}`" :size="22" :label="t(`resources.${key}`)" /> {{ $n(u.cost[key]) }}
            </span>
            <span><GameIcon name="resource.population" :size="22" :label="t('village.population')" /> {{ u.population }}</span>
            <span>⏱ {{ formatDuration(Math.round((u.recruitMillis ?? 0) / 1000)) }}</span>
          </div>
          <form class="recruit-form" @submit.prevent="canRecruit(u) && recruit(u)">
            <input v-model.number="counts[u.key]" type="number" min="1" :max="max(u)" inputmode="numeric" :aria-label="t(`units.${u.key}.name`)" />
            <button type="button" class="link" :disabled="max(u) === 0" @click="counts[u.key] = max(u)">({{ max(u) }})</button>
            <button type="submit" :disabled="!canRecruit(u)">{{ t('village.recruit') }}</button>
          </form>
        </div>
      </li>
    </ul>
  </section>

  <section v-if="locked.length" class="locked">
    <h2>{{ t('village.notAvailable') }}</h2>
    <ul>
      <li v-for="u in locked" :key="u.key">
        <GameIcon :name="`unit.${u.key}`" :size="28" />
        <strong>{{ t(`units.${u.key}.name`) }}</strong>
        <span v-if="u.blockedBy === 'not_researched'" class="muted">
          <i18n-t keypath="village.researchInSmithy" tag="span">
            <template #building>
              <NuxtLink :to="`/village/${village!.id}/building/smithy`">{{ t('buildings.smithy.name') }}</NuxtLink>
            </template>
          </i18n-t>
        </span>
        <span v-else class="muted">{{ t('village.requiresBuilding', { building: t(`buildings.${u.building}.name`), level: u.requiredLevel }) }}</span>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.units { list-style: none; padding: 0; display: grid; gap: .6rem; margin: 0; }
.unit { display: flex; gap: .75rem; align-items: flex-start; border-bottom: 1px solid var(--line); padding-bottom: .6rem; }
.unit-body { flex: 1; min-width: 0; display: grid; gap: .3rem; }
.unit-body h3 { margin: 0; }
.tech { margin-left: .4rem; padding: .05rem .45rem; border-radius: 999px; background: var(--accent); color: var(--accent-ink); font-size: .75rem; }
.unit-body p { margin: 0; }
.desc { font-size: .9rem; }
.stats { display: flex; flex-wrap: wrap; gap: .75rem; font-size: .9rem; }
.recruit-form { display: flex; gap: .5rem; align-items: center; grid-template-columns: none; }
.recruit-form input { width: 6rem; }
.recruit-form .link { color: var(--accent); font-weight: 600; }
.locked ul { list-style: none; padding: 0; margin: 0; display: grid; }
.locked li { padding: .4rem 0; }
.locked li + li { border-top: 1px solid var(--line); }
.locked li { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; opacity: .85; }
section + section { margin-top: 1.25rem; }
</style>
