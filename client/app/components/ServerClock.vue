<script setup lang="ts">
// The server clock under the screen; ticks on its own so the shell doesn't re-render every second.
const { t, locale } = useI18n()
const { serverNow } = useVillageState()
// One formatter per language (same output as toLocaleTimeString, without building a new one every second).
const format = computed(() => new Intl.DateTimeFormat(locale.value, { hour: 'numeric', minute: 'numeric', second: 'numeric' }))
const time = computed(() => format.value.format(serverNow.value))
</script>

<template>
  <p>{{ t('game.serverTime', { time }) }}</p>
</template>
