<script setup lang="ts">
import type { ReportView } from '~/utils/reports'

const route = useRoute()
const { load } = useVillageState()
const { t } = useI18n()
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
</script>

<template>
  <FormErrors :error="error" />
  <section v-if="report" class="report">
    <p class="report-nav">
      <NuxtLink :to="`/village/${route.params.id}/reports`">← {{ t('reports.title') }}</NuxtLink>
      <span class="mark"><ReportStar :report="report" @changed="r => report && (report.important = r.important)" />
        {{ report.important ? t('reports.important') : t('reports.markImportant') }}</span>
    </p>
    <ReportBody :report="report" />
    <ReportSharePanel :report="report" />
  </section>
</template>

<style scoped>
.report-nav { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; }
.mark { display: inline-flex; align-items: center; gap: .2rem; font-size: .9rem; color: var(--muted); }
</style>
