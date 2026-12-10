<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { UNIT_ORDER, unitRows, type ReportView } from '~/utils/reports'
import type { VillageRef } from '~/utils/army'

const route = useRoute()
const { load } = useVillageState()
const { t, locale } = useI18n()
const displayName = useVillageName()
const report = ref<ReportView | null>(null)
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    report.value = await api<ReportView>(`/api/reports/${route.params.reportId}`)
    // Opening a report marks it read; refresh the unread count in the menu.
    load()
  } catch (e) {
    error.value = e
  }
})

function name(v: VillageRef) {
  return `${displayName(v.name)} ${t('village.coords', { x: v.x, y: v.y })}`
}

const attackerRows = computed(() => report.value ? unitRows(report.value.data.attackerSent, report.value.data.attackerLost, UNIT_ORDER) : [])
const defenderRows = computed(() => report.value ? unitRows(report.value.data.defenderUnits, report.value.data.defenderLost, UNIT_ORDER) : [])
</script>

<template>
  <FormErrors :error="error" />
  <section v-if="report" class="report">
    <p><NuxtLink :to="`/village/${route.params.id}/reports`">← {{ t('reports.title') }}</NuxtLink></p>
    <h1>{{ t(`reports.kind.${report.kind}`, { attacker: displayName(report.data.attacker.name), defender: displayName(report.data.defender.name) }) }}</h1>
    <p class="muted">{{ new Date(report.happenedAt).toLocaleString(locale, { dateStyle: 'medium', timeStyle: 'short' }) }}</p>
    <p class="outcome" :class="report.data.attackerWon ? 'won' : 'lost'">
      {{ report.data.attackerWon ? t('reports.attackerWon') : t('reports.defenderWon') }}
    </p>

    <section class="card side">
      <h2>{{ t('reports.attacker') }}</h2>
      <p>{{ name(report.data.attacker) }}<template v-if="report.data.attacker.playerName"> · {{ report.data.attacker.playerName }}</template></p>
      <table>
        <thead><tr><th>{{ t('reports.unit') }}</th><th>{{ t('reports.sent') }}</th><th>{{ t('reports.lost') }}</th></tr></thead>
        <tbody>
          <tr v-for="row in attackerRows" :key="row.key">
            <td><GameIcon :name="`unit.${row.key}`" :size="20" /> {{ t(`units.${row.key}.name`) }}</td>
            <td>{{ row.sent }}</td>
            <td class="lost">{{ row.lost }}</td>
          </tr>
        </tbody>
      </table>
    </section>

    <section class="card side">
      <h2>{{ t('reports.defender') }}</h2>
      <p>{{ name(report.data.defender) }}<template v-if="report.data.defender.playerName"> · {{ report.data.defender.playerName }}</template></p>
      <p v-if="!report.data.defenderUnits" class="muted">{{ t('reports.noInformation') }}</p>
      <p v-else-if="!defenderRows.length" class="muted">{{ t('reports.noDefenders') }}</p>
      <table v-else>
        <thead><tr><th>{{ t('reports.unit') }}</th><th>{{ t('reports.present') }}</th><th>{{ t('reports.lost') }}</th></tr></thead>
        <tbody>
          <tr v-for="row in defenderRows" :key="row.key">
            <td><GameIcon :name="`unit.${row.key}`" :size="20" /> {{ t(`units.${row.key}.name`) }}</td>
            <td>{{ row.sent }}</td>
            <td class="lost">{{ row.lost }}</td>
          </tr>
        </tbody>
      </table>
      <p v-if="report.data.defenderUnits && report.data.rampartLevel" class="muted">{{ t('reports.rampart', { level: report.data.rampartLevel }) }}</p>
      <template v-if="report.data.conquest">
        <p v-if="report.data.conquest.conquered" class="siege">{{ t('reports.conquered', { village: displayName(report.data.defender.name) }) }}</p>
        <p v-else class="siege">{{ t('reports.allegianceDropped', { before: report.data.conquest.allegianceBefore, after: report.data.conquest.allegianceAfter }) }}</p>
      </template>
      <template v-if="report.data.siege">
        <p v-if="report.data.siege.rampartInBattle !== report.data.rampartLevel" class="muted">{{ t('reports.siegeRampart', { level: report.data.siege.rampartInBattle }) }}</p>
        <p v-if="report.data.siege.rampartAfter < report.data.rampartLevel" class="siege">{{ t('reports.rampartDamaged', { before: report.data.rampartLevel, after: report.data.siege.rampartAfter }) }}</p>
        <template v-if="report.data.siege.target && report.data.attackerWon">
          <p v-if="report.data.siege.targetAfter < report.data.siege.targetBefore" class="siege">{{ t('reports.buildingDamaged', { building: t(`buildings.${report.data.siege.target}.name`), before: report.data.siege.targetBefore, after: report.data.siege.targetAfter }) }}</p>
          <p v-else class="muted">{{ t('reports.buildingHeld', { building: t(`buildings.${report.data.siege.target}.name`), level: report.data.siege.targetBefore }) }}</p>
        </template>
      </template>
    </section>

    <section v-if="report.data.attackerWon" class="card">
      <h2>{{ t('army.loot') }}</h2>
      <p class="loot">
        <span v-for="key in RESOURCE_KEYS" :key="key"><GameIcon :name="`resource.${key}`" :size="18" :label="t(`resources.${key}`)" /> {{ report.data.loot[key] }}</span>
        <span class="muted">{{ t('reports.carry', { amount: report.data.carryCapacity }) }}</span>
      </p>
    </section>
  </section>
</template>

<style scoped>
.outcome { font-weight: 700; font-size: 1.1rem; }
.outcome.won { color: #3f6a3a; }
.outcome.lost { color: var(--danger); }
.side table { width: 100%; border-collapse: collapse; }
.side th, .side td { text-align: left; padding: .3rem .25rem; border-bottom: 1px solid var(--line); }
.side td img { vertical-align: middle; }
.lost { color: var(--danger); }
.siege { font-weight: 600; color: var(--danger); }
.loot { display: flex; gap: 1rem; flex-wrap: wrap; align-items: center; }
</style>
