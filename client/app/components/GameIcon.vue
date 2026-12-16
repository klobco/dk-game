<script setup lang="ts">
// Shows any game image by key, for example <GameIcon name="building.sawmill" />. The active skin decides the file.
const props = withDefaults(defineProps<{ name: string; size?: number; label?: string }>(), { size: 32, label: '' })
const { icon, ready } = useSkin()
const src = computed(() => (ready.value ? icon(props.name) : undefined))
</script>

<template>
  <img :src="src" :width="size" :height="size" :alt="src ? label : ''" class="game-icon" :aria-hidden="label ? undefined : 'true'" />
</template>
