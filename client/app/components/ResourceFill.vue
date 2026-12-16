<script setup lang="ts">
import type { ResourceKey } from '~/utils/resources'

// The thin bar under a resource: how full the storehouse is. Ticks on its own, like ResourceAmount.
const props = defineProps<{ res: ResourceKey }>()
const { village, current } = useVillageState()
const scale = computed(() => {
  const cap = village.value?.storageCapacity ?? 0
  const amount = current.value?.[props.res] ?? 0
  return cap > 0 ? Math.min(1, amount / cap) : 0
})
</script>

<template>
  <span :style="{ transform: `scaleX(${scale})` }" aria-hidden="true" />
</template>
