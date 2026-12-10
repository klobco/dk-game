<script setup lang="ts">
import type { ReportView } from '~/utils/reports'

const route = useRoute()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const { t, locale } = useI18n()
const displayName = useVillageName()
const reports = ref<ReportView[] | null>(null)
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    reports.value = await api<ReportView[]>(`/api/worlds/${worldId.value}/reports`)
  } catch (e) {
    error.value = e
  }
})

function when(iso: string) {
  return new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}

function good(r: ReportView) {
  return r.kind === 'attack_won' || r.kind === 'defense_won'
}
</script>

<template>
  <section>
    <h1>{{ t('reports.title') }}</h1>
    <FormErrors :error="error" />
    <p v-if="reports && !reports.length" class="muted">{{ t('reports.empty') }}</p>
    <ul v-else-if="reports" class="report-list">
      <li v-for="r in reports" :key="r.id">
        <NuxtLink :to="`/village/${route.params.id}/report/${r.id}`" class="report-row" :class="{ unread: !r.read }">
          <span class="dot" :class="good(r) ? 'good' : 'bad'" />
          <span class="title">{{ t(`reports.kind.${r.kind}`, { attacker: displayName(r.data.attacker.name), defender: displayName(r.data.defender.name) }) }}</span>
          <small class="muted">{{ when(r.happenedAt) }}</small>
        </NuxtLink>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.report-list { list-style: none; padding: 0; display: grid; gap: .5rem; }
.report-row { display: flex; gap: .6rem; align-items: center; text-decoration: none; color: inherit; flex-wrap: wrap; }
.report-row.unread .title { font-weight: 700; }
.title { flex: 1; min-width: 12rem; }
.dot { width: .8rem; height: .8rem; border-radius: 50%; flex: none; }
.dot.good { background: #3f6a3a; }
.dot.bad { background: var(--danger); }
</style>
