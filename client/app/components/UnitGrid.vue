<script setup lang="ts">
import { UNIT_ORDER } from '~/utils/reports'

// Every unit type as an icon column with a count row and a losses row, like a battle sheet.
// Zeros are dimmed so the units that took part stand out.
// lostHidden: the losses were hidden by whoever shared the report, so they show as "?".
const props = defineProps<{ counts: Record<string, number>; lost?: Record<string, number> | null; countLabel: string; lostHidden?: boolean }>()
const { t } = useI18n()
const keys = computed(() => [...UNIT_ORDER, ...Object.keys(props.counts).filter(k => !UNIT_ORDER.includes(k))])
</script>

<template>
  <div class="grid-wrap">
    <table class="unit-grid">
      <thead>
        <tr>
          <th />
          <th v-for="k in keys" :key="k"><GameIcon :name="`unit.${k}`" :size="28" :label="t(`units.${k}.name`)" :class="{ off: !counts[k] }" /></th>
        </tr>
      </thead>
      <tbody>
        <tr>
          <th>{{ countLabel }}</th>
          <td v-for="k in keys" :key="k" :class="{ zero: !counts[k] }">{{ counts[k] ?? 0 }}</td>
        </tr>
        <tr v-if="lost !== undefined || lostHidden">
          <th>{{ t('reports.lost') }}</th>
          <td v-for="k in keys" :key="k" :class="{ zero: !lost?.[k], lost: lost?.[k] }">{{ lostHidden ? '?' : lost?.[k] ?? 0 }}</td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.grid-wrap { overflow-x: auto; }
.unit-grid { border-collapse: separate; border-spacing: 0; font-variant-numeric: tabular-nums; }
.unit-grid th, .unit-grid td { padding: .2rem .25rem; text-align: center; min-width: 1.9rem; }
.unit-grid tbody th { text-align: left; font-weight: 500; white-space: nowrap; padding-right: .5rem; }
.unit-grid :deep(img.off) { opacity: .3; filter: grayscale(1); }
.zero { color: var(--muted); opacity: .6; }
.lost { color: var(--danger); font-weight: 600; }
</style>
