<script setup lang="ts">
import type { ReportView } from '~/utils/reports'

// A report shared by link. Anyone can open it, without logging in; the hidden parts never leave the server.
const route = useRoute()
const { t } = useI18n()
const report = ref<(Pick<ReportView, 'kind' | 'happenedAt' | 'data'> & { hidden: string[] }) | null>(null)
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    report.value = await api(`/api/public/reports/${route.params.token}`)
  } catch (e) {
    error.value = e
  }
})
</script>

<template>
  <section class="public-report">
    <h1 class="page-title">{{ t('reports.share.publicTitle') }}</h1>
    <FormErrors :error="error" />
    <div v-if="report" class="card">
      <ReportBody :report="report" />
    </div>
    <p class="muted"><NuxtLink to="/">{{ t('reports.share.playToo') }}</NuxtLink></p>
  </section>
</template>

<style scoped>
.public-report { max-width: 46rem; margin: 1rem auto; padding: 0 .75rem; }
.page-title { font-size: 1.4rem; }
</style>
