<script setup lang="ts">
import { RESOURCE_KEYS, canAfford, resourcesAfter, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil, serverOffsetMs } from '~/utils/time'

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
  serverTime: string
}

const route = useRoute()
const { t } = useI18n()
const village = ref<VillageView | null>(null)
const error = ref<unknown>(null)
const actionError = ref<unknown>(null)
const busy = ref(false)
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

async function upgrade(b: Building) {
  busy.value = true
  actionError.value = null
  try {
    show(await api<VillageView>(`/api/villages/${route.params.id}/build`, { method: 'POST', body: { building: b.key } }))
  } catch (e) {
    actionError.value = e
  } finally {
    busy.value = false
  }
}

async function cancel(order: QueuedBuild) {
  busy.value = true
  actionError.value = null
  try {
    show(await api<VillageView>(`/api/villages/${route.params.id}/build/${order.id}`, { method: 'DELETE' }))
  } catch (e) {
    actionError.value = e
  } finally {
    busy.value = false
  }
}

onMounted(() => {
  load()
  timer = setInterval(async () => {
    now.value = Date.now()
    // When the first order finishes, ask the server for the new state (it applies the upgrade).
    const first = village.value?.buildQueue[0]
    if (first && !refreshing && secondsUntil(first.finishesAt, now.value, offset.value) === 0) {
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
      </div>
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

    <FormErrors :error="actionError" />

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
  </section>
</template>
