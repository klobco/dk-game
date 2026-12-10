<script setup lang="ts">
// A village name with coordinates, linking to the map centred on it. Used in reports and messages.
const props = defineProps<{ name: string; x: number; y: number }>()
const route = useRoute()
const { t } = useI18n()
const displayName = useVillageName()
const to = computed(() => ({ path: `/village/${route.params.id}/map`, query: { x: props.x, y: props.y } }))
</script>

<template>
  <NuxtLink :to="to" class="game-link">{{ displayName(name) }} {{ t('village.coords', { x, y }) }}</NuxtLink>
</template>
