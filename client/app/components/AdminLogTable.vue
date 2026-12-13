<script setup lang="ts">
import type { LogEntry } from '~/utils/admin'

defineProps<{ entries: LogEntry[] }>()
const { t, te, locale } = useI18n()
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
const link = (e: LogEntry) => e.targetType === 'world' ? `/admin/worlds/${e.targetId}` : e.targetType === 'account' ? `/admin/accounts/${e.targetId}` : null
</script>

<template>
  <p v-if="!entries.length" class="muted">{{ t('admin.logEmpty') }}</p>
  <div v-else class="scroll">
    <div class="table-scroll">
      <table class="admin-table">
        <thead><tr><th>{{ t('admin.logWhen') }}</th><th>{{ t('admin.logWho') }}</th><th>{{ t('admin.logWhat') }}</th><th>{{ t('admin.logTarget') }}</th><th>{{ t('admin.logDetails') }}</th></tr></thead>
        <tbody>
          <tr v-for="e in entries" :key="e.id">
            <td class="nowrap">{{ when(e.at) }}</td>
            <td>{{ e.adminEmail }}</td>
            <td>{{ te(`admin.action.${e.action}`) ? t(`admin.action.${e.action}`) : e.action }}</td>
            <td><NuxtLink v-if="link(e)" :to="link(e)!">{{ e.targetType }} #{{ e.targetId }}</NuxtLink><span v-else>{{ e.targetType }} #{{ e.targetId }}</span></td>
            <td><code class="details">{{ e.details }}</code></td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.scroll { overflow-x: auto; }
.nowrap { white-space: nowrap; }
.details { font-size: .78rem; word-break: break-all; display: block; max-width: 40rem; }
</style>
