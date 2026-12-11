<script setup lang="ts">
import type { TribeEvent } from '~/utils/tribe'

// One line of the tribe's event log. Names come from the time of the event.
const props = defineProps<{ event: TribeEvent }>()
const { t, te } = useI18n()

const text = computed(() => {
  const d = props.event.data
  const params: Record<string, string> = { ...d }
  if (d.role) params.role = t(`tribe.role.${d.role}`)
  if (d.relation) params.relation = t(`tribe.relation.${d.relation}`)
  const key = `tribe.event.${props.event.kind}${d.by && te(`tribe.event.${props.event.kind}_by`) ? '_by' : ''}`
  return te(key) ? t(key, params) : props.event.kind
})
</script>

<template>
  <span>{{ text }}</span>
</template>
