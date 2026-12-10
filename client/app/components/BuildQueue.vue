<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import type { QueuedBuild } from '~/utils/village'

const { t, locale } = useI18n()
const { village, now, offset, busy, act } = useVillageState()

function remaining(order: QueuedBuild) {
  return secondsUntil(order.finishesAt, now.value, offset.value)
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
        <strong>{{ formatDuration(remaining(order)) }}</strong>
        <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
        <button v-if="i === village.buildQueue.length - 1" type="button" class="secondary" :disabled="busy" @click="cancel(order)">
          {{ t('village.cancel') }}
        </button>
      </li>
    </ol>
  </section>
</template>
