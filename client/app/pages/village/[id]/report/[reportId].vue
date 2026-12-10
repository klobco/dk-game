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
    <p><NuxtLink :to="`/village/${route.params.id}/reports`">← {{ t('reports.title') }}</NuxtLink></p>
    <ReportBody :report="report" />
    <ReportSharePanel :report="report" />
  </section>
</template>
