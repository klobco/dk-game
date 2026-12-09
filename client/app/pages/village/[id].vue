<script setup lang="ts">
import { RESOURCE_KEYS, resourcesAfter, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'

interface Building {
  key: string
  level: number
  maxLevel: number
  nextCost: Resources | null
  nextBuildSeconds: number | null
  missingRequirements: { building: string; level: number }[]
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
  serverTime: string
}

const route = useRoute()
const { t } = useI18n()
const village = ref<VillageView | null>(null)
const error = ref<unknown>(null)
// Resources tick from the moment the response arrived, using the local clock, so a wrong device clock doesn't matter.
const loadedAt = ref(0)
const now = ref(Date.now())
let timer: ReturnType<typeof setInterval> | undefined

async function load() {
  try {
    village.value = await api<VillageView>(`/api/villages/${route.params.id}`)
    loadedAt.value = Date.now()
    now.value = loadedAt.value
  } catch (e) {
    error.value = e
  }
}

onMounted(() => {
  load()
  timer = setInterval(() => (now.value = Date.now()), 1000)
})
onBeforeUnmount(() => clearInterval(timer))

const current = computed(() => {
  const v = village.value
  if (!v) return null
  return resourcesAfter(v.resources, v.productionPerHour, v.storageCapacity, now.value - loadedAt.value)
})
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
            <button type="button" disabled :title="t('village.upgradeSoon')">{{ t('village.level', { level: b.level + 1 }) }}</button>
          </div>
        </div>
      </li>
    </ul>
  </section>
</template>
