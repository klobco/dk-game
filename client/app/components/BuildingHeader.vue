<script setup lang="ts">
import { RESOURCE_KEYS, canAfford } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { lacksPopulation, type Building } from '~/utils/village'
import { sceneKey } from '~/utils/scene'
import { stableComputed } from '~/utils/stable'

// Top of every building screen: picture, name and level. Buildings are built and upgraded
// only from the Keep, so only the Keep screen passes `upgradable` and shows cost and button.
const props = defineProps<{ building: Building; upgradable?: boolean }>()
const { t } = useI18n()
const { village, current, busy, act } = useVillageState()
const b = computed(() => props.building)
const { icon } = useSkin()

const canUpgrade = computed(() =>
  !busy.value && !b.value.blockedBy && !!b.value.nextCost && !!current.value && canAfford(current.value, b.value.nextCost))

// The stock grows every second; these change only when it crosses a cost, so the row does not re-render each tick.
const short = stableComputed(() => {
  const c = current.value
  const cost = b.value.nextCost
  return c && cost ? RESOURCE_KEYS.filter(k => c[k] < cost[k]) : []
})
const hasStock = computed(() => !!current.value)
const populationShort = computed(() => lacksPopulation(village.value, b.value))

function upgrade() {
  return act('/build', { method: 'POST', body: { building: b.value.key } })
}
</script>

<template>
  <header class="building-header">
    <div class="picture" aria-hidden="true">
      <img :src="icon(sceneKey(b.key, b.level, b.maxLevel))" alt="">
    </div>
    <div class="body">
      <h1>
        {{ t(`buildings.${b.key}.name`) }}
        <small class="muted">{{ b.level > 0 ? t('village.level', { level: b.level }) : t('village.notBuilt') }}</small>
      </h1>
      <p v-if="b.missingRequirements.length" class="requirement">
        <span v-for="r in b.missingRequirements" :key="r.building">
          {{ t('village.requires', { building: t(`buildings.${r.building}.name`), level: r.level }) }}
        </span>
      </p>
      <p v-else-if="!b.nextCost" class="muted">{{ t('village.maxed') }}</p>
      <p v-else-if="!upgradable" class="muted">
        <i18n-t keypath="village.upgradeInKeep" tag="span">
          <template #building>
            <NuxtLink v-if="village" :to="`/village/${village.id}/building/keep`">{{ t('buildings.keep.name') }}</NuxtLink>
          </template>
        </i18n-t>
      </p>
      <div v-else-if="hasStock" class="cost">
        <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: short.includes(key) }">
          <GameIcon :name="`resource.${key}`" :size="22" :label="t(`resources.${key}`)" /> {{ $n(b.nextCost[key]) }}
        </span>
        <span v-if="b.nextPopulation" :class="{ short: populationShort }">
          <GameIcon name="resource.population" :size="22" :label="t('village.populationNeeded')" /> {{ $n(b.nextPopulation) }}
        </span>
        <span>⏱ {{ formatDuration(b.nextBuildSeconds ?? 0) }}</span>
        <button type="button" :disabled="!canUpgrade" @click="upgrade">
          {{ b.queuedLevel === 0 ? t('village.build') : t('village.upgradeTo', { level: b.queuedLevel + 1 }) }}
        </button>
        <small v-if="b.blockedBy && b.blockedBy !== 'requirements_not_met'" class="muted">{{ t(`errors.${b.blockedBy}`) }}</small>
      </div>
    </div>
  </header>
</template>

<style scoped>
.building-header { display: flex; gap: 1rem; align-items: flex-start; margin-bottom: 1rem; }
.picture {
  flex: none; width: 10.5rem; aspect-ratio: 240 / 170; border-radius: 12px; border: 1px solid rgba(107, 68, 34, .4); overflow: hidden;
  background: radial-gradient(ellipse at 50% 85%, #c8b582 0 30%, transparent 31%), radial-gradient(ellipse at 50% 30%, #a8c674, #7fa451);
  box-shadow: inset 0 0 18px rgba(30, 40, 10, .45), 0 2px 5px rgba(0, 0, 0, .35);
}
.picture img { width: 100%; display: block; margin-top: -4%; }
@media (max-width: 600px) {
  .building-header { gap: .6rem; }
  .picture { width: 6.5rem; }
  .body h1 { font-size: 1.25rem; }
}
.body { flex: 1; min-width: 0; }
.body h1 { font-size: 1.5rem; }
.body p { margin: .25rem 0; }
</style>
