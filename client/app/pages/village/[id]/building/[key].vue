<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntilFull, type BuildingDetail } from '~/utils/village'

const route = useRoute()
const { t } = useI18n()
const { village, current } = useVillageState()
const key = computed(() => route.params.key as string)
const building = computed(() => village.value?.buildings.find(b => b.key === key.value) ?? null)
const trains = computed(() => (village.value?.units ?? []).some(u => u.building === key.value))

const detail = ref<BuildingDetail | null>(null)
async function loadDetail() {
  if (key.value === 'keep' || key.value === 'smithy' || trains.value) return
  try {
    detail.value = await api<BuildingDetail>(`/api/villages/${route.params.id}/buildings/${key.value}`)
  } catch {
    detail.value = null
  }
}
onMounted(loadDetail)
// The queued level changes the next level shown; reload them when the village changes it.
watch(() => building.value?.queuedLevel, loadDetail)

function effectValue(value: number) {
  if (!detail.value) return ''
  switch (detail.value.effect) {
    case 'production_per_hour': return t('village.perHour', { amount: Math.round(value) })
    case 'storage_capacity':
    case 'population_cap': return Math.round(value).toLocaleString()
    case 'build_time_percent':
    case 'training_time_percent': return `${Math.round(value)} %`
    case 'defense_bonus_percent': return `+${Math.round(value)} %`
    case 'merchants': return Math.round(value).toLocaleString()
  }
}

const RESOURCE_OF: Record<string, 'timber' | 'stone' | 'ore'> = { sawmill: 'timber', quarry: 'stone', mine: 'ore' }
const produces = computed(() => RESOURCE_OF[key.value] ?? null)
</script>

<template>
  <div v-if="village && building">
    <BuildingHeader :building="building" :upgradable="key === 'keep'" />

    <template v-if="key === 'keep'">
      <BuildQueue />
      <h2 class="spaced">{{ t('village.buildings') }}</h2>
      <ul class="buildings">
        <li v-for="b in village.buildings" :key="b.key">
          <NuxtLink :to="`/village/${village.id}/building/${b.key}`" class="building-row" :class="{ unbuilt: b.level === 0 }">
            <GameIcon :name="`building.${b.key}`" :size="36" />
            <span class="name-block">
              <span class="name">{{ t(`buildings.${b.key}.name`) }}</span>
              <small class="muted">{{ b.level > 0 ? t('village.level', { level: b.level }) : t('village.notBuilt') }}
                <span v-if="b.queuedLevel > b.level" class="queued">→ {{ b.queuedLevel }}</span></small>
            </span>
          </NuxtLink>
          <KeepUpgradeButton :building="b" />
        </li>
      </ul>
      <VillageRenameBox />
    </template>

    <SmithyPanel v-else-if="key === 'smithy' && building.level > 0" />
    <p v-else-if="key === 'smithy'" class="muted">{{ t('village.buildFirst', { building: t('buildings.smithy.name') }) }}</p>
    <template v-else-if="key === 'manor' && building.level > 0">
      <ManorPanel />
      <RecruitPanel building="manor" />
    </template>
    <RecruitPanel v-else-if="trains && building.level > 0" :building="key" />
    <p v-else-if="trains" class="muted">{{ t('village.buildFirst', { building: t(`buildings.${key}.name`) }) }}</p>

    <template v-else-if="detail">
      <p v-if="key !== 'market' || building.level === 0" class="effect-now">
        <strong>{{ t(`effects.${detail.effect}`) }}:</strong> {{ effectValue(detail.currentValue) }}
      </p>

      <MarketPanel v-if="key === 'market' && building.level > 0" />

      <table v-if="key === 'storehouse' && current" class="table">
        <thead><tr><th>{{ t('village.resource') }}</th><th>{{ t('village.amount') }}</th><th>{{ t('village.fullIn') }}</th></tr></thead>
        <tbody>
          <tr v-for="r in RESOURCE_KEYS" :key="r">
            <td><GameIcon :name="`resource.${r}`" :size="24" /> {{ t(`resources.${r}`) }}</td>
            <td>{{ $n(Math.floor(current[r])) }} / {{ $n(village.storageCapacity) }}</td>
            <td>{{ secondsUntilFull(current[r], village.productionPerHour[r], village.storageCapacity) === 0 ? t('village.full') : formatDuration(secondsUntilFull(current[r], village.productionPerHour[r], village.storageCapacity) ?? 0) }}</td>
          </tr>
        </tbody>
      </table>

      <table v-if="key === 'granary'" class="table">
        <tbody>
          <tr><td>{{ t('village.populationBuildings') }}</td><td>{{ village.population.buildings }}</td></tr>
          <tr><td>{{ t('village.populationUnits') }}</td><td>{{ village.population.units }}</td></tr>
          <tr><th>{{ t('village.populationFree') }}</th><th>{{ village.population.cap - village.population.used }}</th></tr>
        </tbody>
      </table>

      <p v-if="produces && current" class="muted">
        <GameIcon :name="`resource.${produces}`" :size="24" />
        {{ t('village.inStore', { amount: Math.floor(current[produces]), capacity: village.storageCapacity }) }}
      </p>

      <template v-if="detail.next">
        <h2 class="spaced">{{ t('village.nextLevels') }}</h2>
        <table class="table next">
          <tbody>
            <tr>
              <th>{{ t(`effects.${detail.effect}`) }}</th>
              <td>
                {{ t('village.now') }}: {{ effectValue(detail.currentValue) }}
                → <strong>{{ t('village.nextLevel', { level: detail.next.level }) }}: {{ effectValue(detail.next.value) }}</strong>
              </td>
            </tr>
            <tr>
              <th>{{ t('village.nextCost') }}</th>
              <td>
                <div class="costs">
                  <span v-for="r in RESOURCE_KEYS" :key="r"><GameIcon :name="`resource.${r}`" :size="20" /> {{ $n(detail.next.cost[r]) }}</span>
                  <span v-if="detail.next.population"><GameIcon name="resource.population" :size="20" :label="t('village.populationNeeded')" /> {{ $n(detail.next.population) }}</span>
                  <span>⏱ {{ formatDuration(detail.next.buildSeconds) }}</span>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </template>
    </template>
  </div>
  <p v-else-if="village" class="muted">{{ t('errors.unknown_building') }}</p>
</template>

<style scoped>
.spaced { margin-top: 1.25rem; }
.buildings { list-style: none; padding: 0; margin: 0; display: grid; gap: 0; border: 1px solid var(--line); border-radius: 6px; overflow: hidden; background: var(--panel); }
.buildings li { display: flex; align-items: center; gap: .4rem .8rem; flex-wrap: wrap; padding: .4rem .6rem; border-bottom: 1px solid var(--line); }
.buildings li:last-child { border-bottom: 0; }
.buildings li:nth-child(even) { background: rgba(227, 203, 152, .22); }
.buildings li:hover { background: rgba(240, 200, 115, .22); }
.name-block { display: grid; line-height: 1.2; }
.name-block .name { font-size: 1.02rem; }
.building-row { display: flex; align-items: center; gap: .5rem; flex: 1; min-width: 12rem; color: var(--ink); text-decoration: none; }
.building-row.unbuilt img { opacity: .5; }
.building-row .name { font-weight: 600; }
.queued { color: var(--accent); font-weight: 600; }
.effect-now { font-size: 1.1rem; }
.table { width: 100%; border-collapse: separate; border-spacing: 0; margin: .5rem 0; }
.table th, .table td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.table.next th { width: 40%; }
.costs { display: flex; flex-wrap: wrap; gap: .2rem .6rem; }
</style>
