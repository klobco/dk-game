<script setup lang="ts">
import { RESOURCE_KEYS, canAfford } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import type { Building } from '~/utils/village'

// Top of every building screen: picture, name, level, what it does and the upgrade button.
const props = defineProps<{ building: Building }>()
const { t } = useI18n()
const { current, busy, act } = useVillageState()
const b = computed(() => props.building)

const canUpgrade = computed(() =>
  !busy.value && !b.value.blockedBy && !!b.value.nextCost && !!current.value && canAfford(current.value, b.value.nextCost))

function upgrade() {
  return act('/build', { method: 'POST', body: { building: b.value.key } })
}
</script>

<template>
  <header class="building-header">
    <GameIcon :name="`building.${b.key}`" :size="64" />
    <div class="body">
      <h1>
        {{ t(`buildings.${b.key}.name`) }}
        <small class="muted">{{ b.level > 0 ? t('village.level', { level: b.level }) : t('village.notBuilt') }}</small>
      </h1>
      <p class="muted">{{ t(`buildings.${b.key}.description`) }}</p>
      <p v-if="b.missingRequirements.length" class="requirement">
        <span v-for="r in b.missingRequirements" :key="r.building">
          {{ t('village.requires', { building: t(`buildings.${r.building}.name`), level: r.level }) }}
        </span>
      </p>
      <p v-else-if="!b.nextCost" class="muted">{{ t('village.maxed') }}</p>
      <div v-else-if="current" class="cost">
        <span v-for="key in RESOURCE_KEYS" :key="key" :class="{ short: current[key] < b.nextCost[key] }">
          <GameIcon :name="`resource.${key}`" :size="16" :label="t(`resources.${key}`)" /> {{ b.nextCost[key] }}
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
.body { flex: 1; min-width: 0; }
.body h1 { font-size: 1.5rem; }
.body p { margin: .25rem 0; }
</style>
