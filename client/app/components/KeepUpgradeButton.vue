<script setup lang="ts">
import { RESOURCE_KEYS, canAfford } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { stableComputed } from '~/utils/stable'
import { lacksPopulation, type Building } from '~/utils/village'

// Compact cost + upgrade button for the Keep's building list.
const props = defineProps<{ building: Building }>()
const { t } = useI18n()
const { village, current, busy, act } = useVillageState()
const b = computed(() => props.building)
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
</script>

<template>
  <span v-if="b.missingRequirements.length" class="muted small">
    {{ t('village.requires', { building: t(`buildings.${b.missingRequirements[0]!.building}.name`), level: b.missingRequirements[0]!.level }) }}
  </span>
  <span v-else-if="!b.nextCost" class="muted small">{{ t('village.maxed') }}</span>
  <span v-else-if="hasStock" class="cost small">
    <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: short.includes(key) }">
      <GameIcon :name="`resource.${key}`" :size="20" /> {{ $n(b.nextCost[key]) }}
    </span>
    <span v-if="b.nextPopulation" :class="{ short: populationShort }" :title="t('village.populationNeeded')">
      <GameIcon name="resource.population" :size="20" :label="t('village.populationNeeded')" /> {{ $n(b.nextPopulation) }}
    </span>
    <span>⏱ {{ formatDuration(b.nextBuildSeconds ?? 0) }}</span>
    <button type="button" class="small-btn" :disabled="!canUpgrade" :title="b.blockedBy ? t(`errors.${b.blockedBy}`) : ''"
            @click="act('/build', { method: 'POST', body: { building: b.key } })">
      {{ b.queuedLevel === 0 ? t('village.build') : t('village.upgradeTo', { level: b.queuedLevel + 1 }) }}
    </button>
  </span>
</template>

<style scoped>
.small { font-size: .85rem; }
.cost { margin-left: auto; gap: .2rem .7rem; justify-content: flex-end; }
.cost > span { white-space: nowrap; font-variant-numeric: tabular-nums; }
.small-btn { padding: .3rem .6rem; font-size: .85rem; }
</style>
