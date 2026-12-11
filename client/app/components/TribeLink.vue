<script setup lang="ts">
// A tribe's tag linking to its page; plain text without an id.
defineProps<{ tag: string | null; id?: number | null; title?: string }>()
const route = useRoute()
</script>

<template>
  <NuxtLink v-if="tag && id && route.params.id" :to="`/village/${route.params.id}/tribes/${id}`" class="game-link" :title="title">{{ tag }}</NuxtLink>
  <span v-else-if="tag" class="game-name">{{ tag }}</span>
  <span v-else class="muted">---</span>
</template>
