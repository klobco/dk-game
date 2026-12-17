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
      <GameIcon :name="`stat.${c.key}`" :size="26" class="stat-icon" />
      <dd>{{ c.value }}</dd>
      <dt>{{ t(`village.statsShort.${c.key}`) }}</dt>
    </div>
  </dl>
</template>

<style scoped>
.unit-stats {
  display: grid; grid-template-columns: repeat(5, minmax(0, 1fr)); margin: 0;
  border: 1px solid var(--line); border-radius: var(--radius); overflow: hidden; background: var(--panel); max-width: 36rem;
}
.stat {
  display: grid; grid-template-columns: auto minmax(0, 1fr); grid-template-areas: "icon value" "icon label";
  align-items: center; column-gap: .4rem; padding: .3rem .45rem; min-width: 0; cursor: help;
}
.stat + .stat { border-left: 1px solid var(--line); }
.stat-icon { grid-area: icon; }
dd { grid-area: value; margin: 0; font-weight: 700; font-size: 1.02rem; line-height: 1.1; font-variant-numeric: tabular-nums; white-space: nowrap; }
dt { grid-area: label; font-size: .72rem; line-height: 1.15; color: var(--muted); }
@media (max-width: 600px) {
  .stat { grid-template-columns: minmax(0, 1fr); grid-template-areas: "icon" "value" "label"; justify-items: center; text-align: center; row-gap: .1rem; padding: .3rem .2rem; }
  .stat-icon { width: 24px; height: 24px; }
  dd { font-size: .95rem; }
}
</style>
