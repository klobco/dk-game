<script setup lang="ts">
import { REPORT_GROUPS, reportNames, reportTone, type ReportView } from '~/utils/reports'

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
  const n = reportNames(r)
  return t(`reports.kind.${r.kind}`, {
    attacker: displayName(n.attacker), defender: displayName(n.defender), from: displayName(n.from), to: displayName(n.to),
  })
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
    <ul v-else-if="reports" class="report-list">
      <li v-for="r in shown" :key="r.id">
        <NuxtLink :to="`/village/${route.params.id}/report/${r.id}`" class="report-row" :class="{ 'is-unread': !r.read }">
          <span class="dot" :class="reportTone(r.kind)" />
          <span class="title">{{ title(r) }}<small v-if="r.forwardedBy" class="muted"> · {{ t('reports.forwardedBy', { name: r.forwardedBy }) }}</small></span>
          <small class="muted">{{ when(r.happenedAt) }}</small>
        </NuxtLink>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.tabs { display: flex; gap: .3rem; flex-wrap: wrap; border-bottom: 1px solid var(--line); margin: .5rem 0 .75rem; }
.tabs button { background: none; color: var(--ink); border: 1px solid transparent; border-bottom: none; border-radius: 6px 6px 0 0; padding: .35rem .7rem; }
.tabs button.active { background: var(--panel); border-color: var(--line); font-weight: 600; }
.report-list { list-style: none; padding: 0; display: grid; gap: .5rem; }
.report-row { display: flex; gap: .6rem; align-items: center; text-decoration: none; color: inherit; flex-wrap: wrap; }
.report-row.is-unread .title { font-weight: 700; }
.title { flex: 1; min-width: 12rem; }
.dot { width: .8rem; height: .8rem; border-radius: 50%; flex: none; }
.dot.good { background: #3f6a3a; }
.dot.bad { background: var(--danger); }
.dot.neutral { background: #b08a3a; }
</style>
