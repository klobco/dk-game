<script setup lang="ts">
import type { ReportView } from '~/utils/reports'

// Star that marks a report important: important reports are kept, the others expire after 60 days.
const props = defineProps<{ report: ReportView }>()
const emit = defineEmits<{ changed: [report: ReportView] }>()
const { t } = useI18n()
const busy = ref(false)
const error = ref<unknown>(null)

async function toggle() {
  busy.value = true
  error.value = null
  try {
    const updated = await api<ReportView>(`/api/reports/${props.report.id}/important`, {
      method: 'PUT', body: { important: !props.report.important },
    })
    emit('changed', updated)
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <button type="button" class="star" :class="{ on: report.important }" :disabled="busy" :aria-pressed="!!report.important"
    :title="report.important ? t('reports.unmarkImportant') : t('reports.markImportant')"
    :aria-label="report.important ? t('reports.unmarkImportant') : t('reports.markImportant')" @click.prevent.stop="toggle">
    {{ report.important ? '★' : '☆' }}
  </button>
  <FormErrors v-if="error" :error="error" />
</template>

<style scoped>
.star {
  background: none; border: 0; box-shadow: none; text-shadow: none; padding: 0 .2rem; font-size: 1.25rem; line-height: 1;
  color: #9c8360; cursor: pointer;
}
.star:hover:not(:disabled) { background: none; color: #b07a10; }
.star.on { color: #c98a0b; text-shadow: 0 1px 0 rgba(0, 0, 0, .25); }
</style>
