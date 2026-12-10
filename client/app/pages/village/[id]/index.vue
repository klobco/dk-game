<script setup lang="ts">
import { RESOURCE_KEYS, canAfford, resourcesAfter, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil, serverOffsetMs } from '~/utils/time'
import type { QueuedRecruit } from '~/utils/recruit'
import type { MovementView, StationView } from '~/utils/army'
import type { Unit } from '~/components/RecruitPanel.vue'

interface Building {
  key: string
  level: number
  queuedLevel: number
  maxLevel: number
  nextCost: Resources | null
  nextBuildSeconds: number | null
  missingRequirements: { building: string; level: number }[]
  blockedBy: string | null
}
interface QueuedBuild {
  id: number
  building: string
  targetLevel: number
  startsAt: string
  finishesAt: string
}
interface VillageView {
  id: number
  worldId: number
  name: string
  x: number
  y: number
  resources: Resources
  productionPerHour: Resources
  storageCapacity: number
  population: { used: number; cap: number }
  buildings: Building[]
  buildQueue: QueuedBuild[]
  buildQueueSize: number
  units: Unit[]
  recruitQueue: QueuedRecruit[]
  movements: MovementView[]
  stationedHere: StationView[]
  stationedAway: StationView[]
  unreadReports: number
  protectedUntil: string | null
  points: number
  serverTime: string
}

const route = useRoute()
const { t, locale } = useI18n()
const village = ref<VillageView | null>(null)
const error = ref<unknown>(null)
const actionError = ref<unknown>(null)
const busy = ref(false)
const tab = ref<'buildings' | 'troops'>(route.query.tab === 'troops' ? 'troops' : 'buildings')
// Resources tick from the moment the response arrived, using the local clock; countdowns use the server's clock.
const loadedAt = ref(0)
const offset = ref(0)
const now = ref(Date.now())
let timer: ReturnType<typeof setInterval> | undefined
let refreshing = false

function show(view: VillageView) {
  village.value = view
  loadedAt.value = Date.now()
  offset.value = serverOffsetMs(view.serverTime, loadedAt.value)
  now.value = loadedAt.value
}

async function load() {
  try {
    show(await api<VillageView>(`/api/villages/${route.params.id}`))
  } catch (e) {
    error.value = e
  }
}

function upgrade(b: Building) {
  return act('/build', { method: 'POST', body: { building: b.key } })
}

async function act(path: string, options: Parameters<typeof api>[1]) {
  busy.value = true
  actionError.value = null
  try {
    show(await api<VillageView>(`/api/villages/${route.params.id}${path}`, options))
  } catch (e) {
    actionError.value = e
  } finally {
    busy.value = false
  }
}

function cancel(order: QueuedBuild) {
  return act(`/build/${order.id}`, { method: 'DELETE' })
}

function recruit(unit: string, count: number) {
  return act('/recruit', { method: 'POST', body: { unit, count } })
}

function cancelRecruit(order: QueuedRecruit) {
  return act(`/recruit/${order.id}`, { method: 'DELETE' })
}

function sendHome(station: StationView) {
  return act(`/stations/${station.id}`, { method: 'DELETE' })
}

onMounted(() => {
  load()
  timer = setInterval(async () => {
    now.value = Date.now()
    // When a build order or a whole recruit batch finishes, ask the server for the new state.
    // Single units finishing inside a batch are counted locally (RecruitPanel) without a request.
    const v = village.value
    const due = (iso: string) => secondsUntil(iso, now.value, offset.value) === 0
    const first = v?.buildQueue[0]
    const batchDone = v?.recruitQueue.some(o => due(o.finishesAt))
    // Armies arriving are resolved by the server a moment after their time; ask again a second later.
    const arrived = v?.movements.some(m => due(m.arrivesAt) && Date.now() + offset.value - Date.parse(m.arrivesAt) > 1000)
    if (v && !refreshing && ((first && due(first.finishesAt)) || batchDone || arrived)) {
      refreshing = true
      await load()
      refreshing = false
    }
  }, 1000)
})
onBeforeUnmount(() => clearInterval(timer))

const current = computed(() => {
  const v = village.value
  if (!v) return null
  return resourcesAfter(v.resources, v.productionPerHour, v.storageCapacity, now.value - loadedAt.value)
})

function remaining(order: QueuedBuild) {
  return secondsUntil(order.finishesAt, now.value, offset.value)
}

function finishClock(order: QueuedBuild) {
  return new Date(Date.parse(order.finishesAt) - offset.value).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
}

const buildingLevels = computed(() =>
  Object.fromEntries((village.value?.buildings ?? []).map(b => [b.key, b.level])) as Record<string, number>)

function canUpgrade(b: Building) {
  return !busy.value && !b.blockedBy && !!b.nextCost && !!current.value && canAfford(current.value, b.nextCost)
}
</script>

<template>
  <FormErrors :error="error" />
  <section v-if="village && current" class="village">
    <header class="village-head">
      <GameIcon name="village.default" :size="48" />
      <div>
        <h1>{{ village.name }} <span class="muted">{{ t('village.coords', { x: village.x, y: village.y }) }}</span></h1>
        <p class="muted village-meta">
          {{ t('map.points', { points: village.points }) }}
          <span v-if="village.protectedUntil" class="protection">🛡 {{ t('village.protectedUntil', { date: new Date(Date.parse(village.protectedUntil) - offset).toLocaleString(locale, { dateStyle: 'short', timeStyle: 'short' }) }) }}</span>
        </p>
      </div>
      <nav class="village-links">
        <NuxtLink :to="{ path: `/map/${village.worldId}`, query: { x: village.x, y: village.y, fx: village.x, fy: village.y, fv: village.id } }" class="button">
          {{ t('village.map') }}
        </NuxtLink>
        <NuxtLink :to="`/ranking/${village.worldId}`" class="button secondary-link">{{ t('ranking.title') }}</NuxtLink>
        <NuxtLink :to="`/reports/${village.worldId}`" class="button secondary-link">
          {{ t('reports.title') }}<span v-if="village.unreadReports" class="unread">{{ village.unreadReports }}</span>
        </NuxtLink>
      </nav>
    </header>

    <div class="resource-bar">
      <div v-for="key in RESOURCE_KEYS" :key="key" class="resource" :class="{ full: current[key] >= village.storageCapacity }">
        <GameIcon :name="`resource.${key}`" :size="24" :label="t(`resources.${key}`)" />
        <strong>{{ Math.floor(current[key]) }}</strong>
        <small class="muted">{{ t('village.perHour', { amount: Math.round(village.productionPerHour[key]) }) }}</small>
      </div>
      <div class="resource">
        <GameIcon name="building.storehouse" :size="24" />
        <span>{{ t('village.capacity', { amount: village.storageCapacity }) }}</span>
      </div>
      <div class="resource">
        <GameIcon name="resource.population" :size="24" :label="t('village.population')" />
        <strong>{{ village.population.used }} / {{ village.population.cap }}</strong>
      </div>
    </div>

    <nav class="tabs" role="tablist">
      <button type="button" role="tab" :aria-selected="tab === 'buildings'" :class="{ active: tab === 'buildings' }" @click="tab = 'buildings'">
        <GameIcon name="building.keep" :size="20" /> {{ t('village.buildings') }}
      </button>
      <button type="button" role="tab" :aria-selected="tab === 'troops'" :class="{ active: tab === 'troops' }" @click="tab = 'troops'">
        <GameIcon name="building.barracks" :size="20" /> {{ t('village.troops') }}
      </button>
    </nav>

    <FormErrors :error="actionError" />

    <template v-if="tab === 'troops'">
    <p class="send-row">
      <NuxtLink :to="`/village/${village.id}/send`" class="button">{{ t('army.sendTroops') }}</NuxtLink>
    </p>
    <MovementsPanel
      :movements="village.movements"
      :stationed-here="village.stationedHere"
      :stationed-away="village.stationedAway"
      :now="now"
      :offset="offset"
      :busy="busy"
      @send-home="sendHome"
    />
    <RecruitPanel
      :units="village.units"
      :recruit-queue="village.recruitQueue"
      :building-levels="buildingLevels"
      :resources="current"
      :free-population="village.population.cap - village.population.used"
      :server-now="now + offset"
      :offset="offset"
      :busy="busy"
      @recruit="recruit"
      @cancel="cancelRecruit"
    />
    </template>

    <template v-else>
    <section class="card queue">
      <h2>{{ t('village.queue') }} <small class="muted">{{ village.buildQueue.length }} / {{ village.buildQueueSize }}</small></h2>
      <p v-if="!village.buildQueue.length" class="muted">{{ t('village.queueEmpty') }}</p>
      <ol v-else>
        <li v-for="(order, i) in village.buildQueue" :key="order.id" class="queue-item">
          <GameIcon :name="`building.${order.building}`" :size="24" />
          <span>{{ t(`buildings.${order.building}.name`) }} · {{ t('village.level', { level: order.targetLevel }) }}</span>
          <strong>{{ formatDuration(remaining(order)) }}</strong>
          <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
          <button v-if="i === village.buildQueue.length - 1" type="button" class="secondary" :disabled="busy" @click="cancel(order)">
            {{ t('village.cancel') }}
          </button>
        </li>
      </ol>
    </section>

    <h2>{{ t('village.buildings') }}</h2>
    <ul class="buildings">
      <li v-for="b in village.buildings" :key="b.key" class="building card">
        <GameIcon :name="`building.${b.key}`" :size="48" />
        <div class="building-body">
          <h3>
            {{ t(`buildings.${b.key}.name`) }}
            <small class="muted">{{ b.level > 0 ? t('village.level', { level: b.level }) : t('village.notBuilt') }}</small>
          </h3>
          <p class="muted">{{ t(`buildings.${b.key}.description`) }}</p>
          <p v-if="b.missingRequirements.length" class="requirement">
            <span v-for="r in b.missingRequirements" :key="r.building">
              {{ t('village.requires', { building: t(`buildings.${r.building}.name`), level: r.level }) }}
            </span>
          </p>
          <p v-else-if="!b.nextCost" class="muted">{{ t('village.maxed') }}</p>
          <div v-else class="cost">
            <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: current[key] < b.nextCost[key] }">
              <GameIcon :name="`resource.${key}`" :size="16" :label="t(`resources.${key}`)" /> {{ b.nextCost[key] }}
            </span>
            <span>⏱ {{ formatDuration(b.nextBuildSeconds ?? 0) }}</span>
            <button type="button" :disabled="!canUpgrade(b)" @click="upgrade(b)">
              {{ b.queuedLevel === 0 ? t('village.build') : t('village.upgradeTo', { level: b.queuedLevel + 1 }) }}
            </button>
            <small v-if="b.blockedBy && b.blockedBy !== 'requirements_not_met'" class="muted">{{ t(`errors.${b.blockedBy}`) }}</small>
          </div>
        </div>
      </li>
    </ul>
    </template>
  </section>
</template>
