<script setup lang="ts">
import type { ResourceKey } from '~/utils/resources'

// One resource's amount in the resource bar, growing every second. A component of its own so only this
// number re-renders each tick, not the whole village shell around it (that made phones stutter).
const props = defineProps<{ res: ResourceKey }>()
const { t, n } = useI18n()
const { village, current } = useVillageState()
const amount = computed(() => Math.floor(current.value?.[props.res] ?? 0))
</script>

<template>
  <span :title="t('village.inStore', { amount: n(amount), capacity: n(village?.storageCapacity ?? 0) })">{{ n(amount) }}</span>
</template>
