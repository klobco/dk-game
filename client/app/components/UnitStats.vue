<script setup lang="ts">
import { formatDuration } from '~/utils/format'

// A unit's fighting stats as small labelled cells (picture, number, short name), so players
// don't have to guess what each icon means. The full meaning is in each cell's tooltip.
const props = defineProps<{
  attack: number
  defenseInfantry: number
  defenseCavalry: number
  minutesPerTile: number
  carry: number
}>()
const { t, n } = useI18n()

// Short travel time for one tile: "42 s", "22 min", or h:mm:ss for very slow units.
function perTile(minutes: number) {
  if (minutes < 1) return `${Math.round(minutes * 60)} s`
  if (minutes < 60) return `${n(Math.round(minutes * 10) / 10)} min`
  return formatDuration(minutes * 60)
}

const cells = computed(() => [
  { key: 'attack', value: n(props.attack) },
  { key: 'defenseInfantry', value: n(props.defenseInfantry) },
  { key: 'defenseCavalry', value: n(props.defenseCavalry) },
  { key: 'speed', value: perTile(props.minutesPerTile) },
  { key: 'carry', value: n(props.carry) },
])
</script>

<template>
  <dl class="unit-stats">
    <div v-for="c in cells" :key="c.key" class="stat" :title="t(`village.stats.${c.key}`)">
      <dt>{{ t(`village.statsShort.${c.key}`) }}</dt>
      <dd><GameIcon :name="`stat.${c.key}`" :size="18" /> {{ c.value }}</dd>
    </div>
  </dl>
</template>

<style scoped>
.unit-stats {
  display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin: 0;
  border: 1px solid var(--line); border-radius: var(--radius); overflow: hidden; background: var(--panel); max-width: 34rem;
}
.stat { display: grid; grid-template-rows: 1fr auto; padding: .15rem .4rem .25rem; min-width: 0; cursor: help; }
.stat + .stat { border-left: 1px solid var(--line); }
dt { font-size: .72rem; line-height: 1.15; color: var(--muted); }
dd { margin: 0; display: flex; align-items: center; gap: .25rem; font-weight: 600; font-variant-numeric: tabular-nums; white-space: nowrap; }
@media (max-width: 600px) {
  .stat { padding: .15rem .3rem .2rem; }
  dd { gap: .15rem; font-size: .9rem; }
  dd :deep(img) { width: 15px; height: 15px; }
}
</style>
