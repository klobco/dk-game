<script setup lang="ts">
import { REPORT_GROUPS, reportVillages, reportTone, type ReportView } from '~/utils/reports'
import type { VillageRef } from '~/utils/army'

const route = useRoute()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const { t, locale } = useI18n()
const displayName = useVillageName()
const reports = ref<ReportView[] | null>(null)
const error = ref<unknown>(null)
const group = ref<string>('all')

onMounted(async () => {
  try {
    reports.value = await api<ReportView[]>(`/api/worlds/${worldId.value}/reports`)
  } catch (e) {
    error.value = e
  }
})

const shown = computed(() => (reports.value ?? []).filter(r => group.value === 'all' || REPORT_GROUPS[group.value]?.includes(r.kind)))

function title(r: ReportView) {
  const n = reportVillages(r)
  const label = (v: VillageRef | null) => (v ? `${displayName(v.name)} ${t('village.coords', { x: v.x, y: v.y })}` : '')
  const a = label(n.attacker)
  const b = label(n.defender)
  return t(`reports.kind.${r.kind}`, {
    attacker: a, defender: b, from: a, to: b,
    tribe: r.data.tribe?.tag ?? '', relation: r.data.relation ? t(`tribe.relation.${r.data.relation}`) : '',
  })
}

function link(r: ReportView) {
  return `/village/${route.params.id}/report/${r.id}`
}

function open(r: ReportView) {
  navigateTo(link(r))
}

function replace(updated: ReportView) {
  const list = reports.value
  if (!list) return
  const i = list.findIndex(r => r.id === updated.id)
  if (i >= 0) list[i] = { ...list[i]!, important: updated.important }
}

function when(iso: string) {
  return new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}
</script>

<template>
  <section>
    <h1>{{ t('reports.title') }}</h1>
    <nav class="tabs" role="tablist">
      <button v-for="g in ['all', ...Object.keys(REPORT_GROUPS)]" :key="g" type="button" role="tab"
        :class="{ active: group === g }" :aria-selected="group === g" @click="group = g">{{ t(`reports.group.${g}`) }}</button>
    </nav>
    <FormErrors :error="error" />
    <p v-if="reports && !shown.length" class="muted">{{ t('reports.empty') }}</p>
    <table v-else-if="reports" class="report-table">
      <thead>
        <tr>
          <th class="col-star"><span class="sr-only">{{ t('reports.important') }}</span>★</th>
          <th>{{ t('reports.subject') }}</th>
          <th class="col-date">{{ t('reports.received') }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="r in shown" :key="r.id" :class="{ 'is-unread': !r.read, 'is-important': r.important }"
          @click="open(r)">
          <td class="col-star"><ReportStar :report="r" @changed="replace" /></td>
          <td><div class="col-title">
            <span class="dot" :class="reportTone(r.kind)" />
            <NuxtLink :to="link(r)" class="title" @click.stop>{{ title(r) }}</NuxtLink>
            <span v-if="!r.read" class="new">{{ t('reports.new') }}</span>
            <small v-if="r.forwardedBy" class="muted"> · {{ t('reports.forwardedBy', { name: r.forwardedBy }) }}</small>
          </div></td>
          <td class="col-date">{{ when(r.happenedAt) }}</td>
        </tr>
      </tbody>
    </table>
    <p class="retention muted">{{ t('reports.retention') }}</p>
  </section>
</template>

<style scoped>
.report-table { width: 100%; border-collapse: separate; border-spacing: 0; background: var(--panel); }
.report-table th { text-align: left; padding: .5rem .7rem; }
.report-table td { padding: .5rem .7rem; border-bottom: 1px solid #d9c194; vertical-align: middle; }

.report-table tbody tr { cursor: pointer; }
.report-table tbody tr:hover { background: var(--tint); }
.report-table tr.is-important { box-shadow: inset 3px 0 0 #c98a0b; }
.col-star { width: 2.2rem; text-align: center !important; }
.col-title { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.title { color: var(--ink); text-decoration: none; flex: 1 1 0; min-width: 0; }
.new { flex: none; }
.title:hover { text-decoration: underline; color: var(--accent); }
.is-unread .title { font-weight: 700; }
.new { font-size: .72rem; font-weight: 700; text-transform: uppercase; letter-spacing: .03em; background: var(--accent); color: #fff2d2; border-radius: 999px; padding: .05rem .45rem; }
.col-date { width: 1%; white-space: nowrap; text-align: right !important; color: var(--muted); font-variant-numeric: tabular-nums; }
.dot { width: .8rem; height: .8rem; border-radius: 50%; flex: none; box-shadow: 0 0 0 1px rgba(0, 0, 0, .25); }
.dot.good { background: #3f6a3a; }
.dot.bad { background: var(--danger); }
.dot.neutral { background: #b08a3a; }
.retention { margin: .6rem 0 0; font-size: .82rem; }
@media (max-width: 520px) {
  .report-table th.col-date { display: none; }
  .report-table td.col-date { display: block; width: auto; text-align: left !important; padding-top: 0; font-size: .8rem; border-bottom: 0; }
  .report-table tbody tr { display: grid; grid-template-columns: 2.2rem 1fr; border-bottom: 1px solid #d9c194; }
  .report-table td { border-bottom: 0; }
  .report-table td.col-date { grid-column: 2; }
  .report-table thead { display: none; }
}
</style>
