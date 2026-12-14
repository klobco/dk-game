<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import type { QueuedBuild } from '~/utils/village'

const { t, locale } = useI18n()
const { village, now, offset, busy, act } = useVillageState()

// Orders are built one after another: only the first one is under construction and counts down.
// The others show how long they will take once their turn comes.
function remaining(order: QueuedBuild) {
  return secondsUntil(order.finishesAt, now.value, offset.value)
}

function duration(order: QueuedBuild) {
  return Math.round((Date.parse(order.finishesAt) - Date.parse(order.startsAt)) / 1000)
}

function progress(order: QueuedBuild) {
  const total = duration(order)
  return total > 0 ? Math.min(100, Math.max(0, 100 * (1 - remaining(order) / total))) : 100
}

function finishClock(order: QueuedBuild) {
  return new Date(Date.parse(order.finishesAt) - offset.value).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })
}

function cancel(order: QueuedBuild) {
  return act(`/build/${order.id}`, { method: 'DELETE' })
}
</script>

<template>
  <section v-if="village" class="queue">
    <h2>{{ t('village.queue') }} <small class="muted">{{ village.buildQueue.length }} / {{ village.buildQueueSize }}</small></h2>
    <p v-if="!village.buildQueue.length" class="muted">{{ t('village.queueEmpty') }}</p>
    <ol v-else>
      <li v-for="(order, i) in village.buildQueue" :key="order.id" class="queue-item">
        <GameIcon :name="`building.${order.building}`" :size="24" />
        <span>{{ t(`buildings.${order.building}.name`) }} · {{ t('village.level', { level: order.targetLevel }) }}</span>
        <strong v-if="i === 0">{{ formatDuration(remaining(order)) }}</strong>
        <span v-else class="muted">{{ formatDuration(duration(order)) }} · {{ t('village.inLine') }}</span>
        <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
        <button v-if="i === village.buildQueue.length - 1" type="button" class="secondary" :disabled="busy" @click="cancel(order)">
          {{ t('village.cancel') }}
        </button>
        <div v-if="i === 0" class="progress"><span :style="{ transform: `scaleX(${progress(order) / 100})` }" /></div>
      </li>
    </ol>
  </section>
</template>

<style scoped>
.progress { flex-basis: 100%; height: 6px; background: var(--panel-2); border-radius: 999px; overflow: hidden; }
.progress span { display: block; height: 100%; width: 100%; transform-origin: left; transition: transform 1s linear; border-radius: 999px; background: linear-gradient(90deg, #b83a20, #d9a441); }
</style>
