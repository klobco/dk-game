<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsToNextUnit, unitsReady, type QueuedRecruit } from '~/utils/recruit'

// The training queue of one building. Its countdowns tick every second, so it is a component of its own:
// the unit list next to it does not re-render with every tick.
const props = defineProps<{ building: string }>()
const { t, locale } = useI18n()
const { village, serverNow, offset, busy, act } = useVillageState()

const queue = computed(() => (village.value?.recruitQueue ?? []).filter(o => o.building === props.building))

function cancel(order: QueuedRecruit) {
  return act(`/recruit/${order.id}`, { method: 'DELETE' })
}

function isLast(order: QueuedRecruit) {
  return !queue.value.some(o => Date.parse(o.finishesAt) > Date.parse(order.finishesAt))
}

function finishClock(order: QueuedRecruit) {
  return new Date(Date.parse(order.finishesAt) - offset.value).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })
}
</script>

<template>
  <section v-if="queue.length" class="queue">
    <h2>{{ t('village.recruitQueue') }}</h2>
    <ol>
      <li v-for="order in queue" :key="order.id" class="queue-item">
        <GameIcon :name="`unit.${order.unit}`" :size="24" />
        <span>{{ t(`units.${order.unit}.name`) }} · {{ t('village.readyOf', { done: unitsReady(order, serverNow), count: order.count }) }}</span>
        <strong v-if="unitsReady(order, serverNow) < order.count">{{ t('village.nextUnit', { time: formatDuration(secondsToNextUnit(order, serverNow)) }) }}</strong>
        <small class="muted">{{ t('village.finishesAt', { time: finishClock(order) }) }}</small>
        <button v-if="isLast(order)" type="button" class="secondary" :disabled="busy" @click="cancel(order)">{{ t('village.cancel') }}</button>
      </li>
    </ol>
  </section>
</template>
