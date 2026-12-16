<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'

// Time left until `to` (server time), ticking every second. Only this small component re-renders each
// second, not the screen around it: on slow phones whole screens re-rendering every tick made scrolling stutter.
const props = defineProps<{ to: string }>()
const { now, offset } = useVillageState()
const text = computed(() => formatDuration(secondsUntil(props.to, now.value, offset.value)))
</script>

<template>
  <span class="countdown">{{ text }}</span>
</template>
