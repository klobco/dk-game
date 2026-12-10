<script setup lang="ts">
import type { StationView } from '~/utils/army'

const { t } = useI18n()
const { village, now, offset, busy, act } = useVillageState()

function sendHome(station: StationView) {
  return act(`/stations/${station.id}`, { method: 'DELETE' })
}
</script>

<template>
  <div v-if="village">
    <header class="troops-head">
      <h1>{{ t('village.troops') }}</h1>
      <NuxtLink :to="`/village/${village.id}/send`" class="button">{{ t('army.sendTroops') }}</NuxtLink>
    </header>
    <MovementsPanel
      :movements="village.movements"
      :stationed-here="village.stationedHere"
      :stationed-away="village.stationedAway"
      :now="now"
      :offset="offset"
      :busy="busy"
      @send-home="sendHome"
    />
  </div>
</template>

<style scoped>
.troops-head { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; margin-bottom: .75rem; }
.troops-head h1 { margin: 0; }
:deep(.card) { margin-bottom: .75rem; }
</style>
