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
  blockedBy: string | null
}

const props = defineProps<{
  units: Unit[]
  recruitQueue: QueuedRecruit[]
  buildingLevels: Record<string, number>
  resources: Resources
  freePopulation: number
  serverNow: number
  offset: number
  busy: boolean
}>()
const emit = defineEmits<{ recruit: [unit: string, count: number]; cancel: [order: QueuedRecruit] }>()
const { t } = useI18n()

const counts = reactive<Record<string, number | null>>({})
const RECRUIT_BUILDINGS = ['barracks', 'stables']

// Units that finished since the last server response are already usable; show them at home right away.
function homeNow(u: Unit) {
  return u.home + props.recruitQueue
    .filter(o => o.unit === u.key)
    .reduce((sum, o) => sum + unitsReady(o, props.serverNow) - o.done, 0)
}

function trainingNow(u: Unit) {
  return props.recruitQueue
    .filter(o => o.unit === u.key)
    .reduce((sum, o) => sum + o.count - unitsReady(o, props.serverNow), 0)
}

const troops = computed(() => props.units.filter(u => homeNow(u) > 0))

function unitsOf(building: string) {
  return props.units.filter(u => u.building === building)
}

function max(u: Unit) {
  return maxRecruitable(props.resources, u.cost, props.freePopulation, u.population)
}

function canRecruit(u: Unit) {
  const n = counts[u.key] ?? 0
  return !props.busy && !u.blockedBy && n >= 1 && n <= max(u)
}

function recruit(u: Unit) {
  const n = counts[u.key] ?? 0
  emit('recruit', u.key, n)
  counts[u.key] = null
}

function isLastOfBuilding(order: QueuedRecruit) {
  return !props.recruitQueue.some(o => o.building === order.building && Date.parse(o.finishesAt) > Date.parse(order.finishesAt))
}

function finishClock(order: QueuedRecruit) {
  return new Date(Date.parse(order.finishesAt) - props.offset).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
}
</script>

<template>
  <section class="card troops">
    <h2>{{ t('village.troops') }}</h2>
    <p v-if="!troops.length" class="muted">{{ t('village.noTroops') }}</p>
    <ul v-else class="troop-list">
      <li v-for="u in troops" :key="u.key">
        <GameIcon :name="`unit.${u.key}`" :size="28" :label="t(`units.${u.key}.name`)" />
        <strong>{{ homeNow(u) }}</strong>
        <span>{{ t(`units.${u.key}.name`) }}</span>
      </li>
    </ul>
  </section>

  <section class="card queue">
    <h2>{{ t('village.recruitQueue') }}</h2>
    <p v-if="!recruitQueue.length" class="muted">{{ t('village.recruitEmpty') }}</p>
    <ol v-else>
      <li v-for="order in recruitQueue" :key="order.id" class="queue-item">
        <GameIcon :name="`unit.${order.unit}`" :size="24" />
        <span>{{ t(`units.${order.unit}.name`) }} · {{ t('village.readyOf', { done: unitsReady(order, serverNow), count: order.count }) }}</span>
        <strong v-if="unitsReady(order, serverNow) < order.count">{{ t('village.nextUnit', { time: formatDuration(secondsToNextUnit(order, serverNow)) }) }}</strong>
        <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
        <button v-if="isLastOfBuilding(order)" type="button" class="secondary" :disabled="busy" @click="emit('cancel', order)">
          {{ t('village.cancel') }}
        </button>
      </li>
    </ol>
  </section>

  <section v-for="building in RECRUIT_BUILDINGS" :key="building" class="recruit-building">
    <h2>
      <GameIcon :name="`building.${building}`" :size="28" />
      {{ t('village.recruit') }} · {{ t(`buildings.${building}.name`) }}
    </h2>
    <p v-if="!buildingLevels[building]" class="muted card">
      {{ t('village.buildFirst', { building: t(`buildings.${building}.name`) }) }}
    </p>
    <ul v-else class="units">
      <li v-for="u in unitsOf(building)" :key="u.key" class="unit card">
        <GameIcon :name="`unit.${u.key}`" :size="48" />
        <div class="unit-body">
          <h3>
            {{ t(`units.${u.key}.name`) }}
            <small class="muted">{{ t('village.atHome', { count: homeNow(u) }) }}<template v-if="trainingNow(u)">, {{ t('village.inTraining', { count: trainingNow(u) }) }}</template></small>
          </h3>
          <p class="muted">{{ t(`units.${u.key}.description`) }}</p>
          <p class="stats">
            <span :title="t('village.stats.attack')">⚔ {{ u.attack }}</span>
            <span :title="t('village.stats.defenseInfantry')">🛡 {{ u.defenseInfantry }}</span>
            <span :title="t('village.stats.defenseCavalry')">🐎 {{ u.defenseCavalry }}</span>
            <span :title="t('village.stats.speed')">👣 {{ Math.round(u.minutesPerTile * 10) / 10 }}</span>
            <span :title="t('village.stats.carry')">🎒 {{ u.carry }}</span>
          </p>
          <p v-if="u.blockedBy" class="requirement">
            {{ t('village.requiresBuilding', { building: t(`buildings.${u.building}.name`), level: u.requiredLevel }) }}
          </p>
          <div v-else class="cost">
            <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: resources[key] < u.cost[key] }">
              <GameIcon :name="`resource.${key}`" :size="16" :label="t(`resources.${key}`)" /> {{ u.cost[key] }}
            </span>
            <span><GameIcon name="resource.population" :size="16" :label="t('village.population')" /> {{ u.population }}</span>
            <span>⏱ {{ formatDuration(Math.round((u.recruitMillis ?? 0) / 1000)) }} <small class="muted">{{ t('village.perUnit') }}</small></span>
            <form class="recruit-form" @submit.prevent="canRecruit(u) && recruit(u)">
              <input v-model.number="counts[u.key]" type="number" min="1" :max="max(u)" inputmode="numeric" :aria-label="t(`units.${u.key}.name`)" />
              <button type="button" class="link" :disabled="max(u) === 0" @click="counts[u.key] = max(u)">{{ t('village.max') }} ({{ max(u) }})</button>
              <button type="submit" :disabled="!canRecruit(u)">{{ t('village.recruit') }}</button>
            </form>
          </div>
        </div>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.troop-list { display: flex; flex-wrap: wrap; gap: .75rem 1.25rem; list-style: none; padding: 0; margin: 0; }
.troop-list li { display: flex; align-items: center; gap: .4rem; }
.recruit-building h2 { display: flex; align-items: center; gap: .5rem; }
.units { list-style: none; padding: 0; display: grid; gap: .75rem; }
.unit { display: flex; gap: .75rem; align-items: flex-start; }
.unit-body { flex: 1; min-width: 0; }
.unit-body h3 { margin: 0 0 .25rem; }
.unit-body p { margin: .25rem 0; }
.stats { display: flex; flex-wrap: wrap; gap: .75rem; font-size: .9rem; }
.recruit-form { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
.recruit-form input { width: 6rem; }
button.link { background: none; border: none; color: inherit; text-decoration: underline; padding: 0 .25rem; cursor: pointer; }
button.link:disabled { opacity: .5; cursor: default; }
</style>
