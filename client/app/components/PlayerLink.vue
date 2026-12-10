<script setup lang="ts">
// A player's name linking to their profile; plain text when the id is unknown (older reports).
defineProps<{ name: string | null; id?: number | null }>()
const route = useRoute()
</script>

<template>
  <NuxtLink v-if="name && id && route.params.id" :to="`/village/${route.params.id}/player/${id}`" class="game-link">{{ name }}</NuxtLink>
  <span v-else-if="name" class="game-name">{{ name }}</span>
  <span v-else class="muted">---</span>
</template>
