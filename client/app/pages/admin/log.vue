<script setup lang="ts">
import type { LogEntry } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
const { t } = useI18n()
const entries = ref<LogEntry[]>([])
const error = ref<unknown>(null)
onMounted(async () => {
  try {
    entries.value = await api<LogEntry[]>('/api/admin/log')
  } catch (e) {
    error.value = e
  }
})
</script>

<template>
  <div>
    <h1>{{ t('admin.nav.log') }}</h1>
    <FormErrors :error="error" />
    <AdminLogTable :entries="entries" />
  </div>
</template>
