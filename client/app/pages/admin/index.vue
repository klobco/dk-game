<script setup lang="ts">
import type { AdminWorld } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
interface Overview { accounts: number; bannedAccounts: number; admins: number; players: number; worlds: number; accountsLastDay: number }
const { t } = useI18n()
const overview = ref<Overview | null>(null)
const worlds = ref<AdminWorld[]>([])
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    [overview.value, worlds.value] = await Promise.all([api<Overview>('/api/admin/overview'), api<AdminWorld[]>('/api/admin/worlds')])
  } catch (e) {
    error.value = e
  }
})
</script>

<template>
  <div>
    <h1>{{ t('admin.overview.title') }}</h1>
    <FormErrors :error="error" />
    <div v-if="overview" class="tiles">
      <div v-for="key in ['accounts', 'accountsLastDay', 'players', 'worlds', 'bannedAccounts', 'admins'] as const" :key="key" class="tile">
        <strong>{{ overview[key].toLocaleString() }}</strong>
        <span>{{ t(`admin.overview.${key}`) }}</span>
      </div>
    </div>
    <h2>{{ t('admin.nav.worlds') }}</h2>
    <div class="table-scroll">
      <table class="admin-table">
        <thead><tr><th>{{ t('admin.world.name') }}</th><th>{{ t('admin.world.m.speed') }}</th><th>{{ t('admin.world.players') }}</th><th>{{ t('admin.world.villages') }}</th><th>{{ t('admin.world.status') }}</th></tr></thead>
        <tbody>
          <tr v-for="w in worlds" :key="w.id">
            <td><NuxtLink :to="`/admin/worlds/${w.id}`">{{ w.settings.name }}</NuxtLink></td>
            <td>{{ w.settings.speed }}×</td>
            <td>{{ w.stats.players }}</td>
            <td>{{ w.stats.villages }}</td>
            <td>{{ w.settings.openForJoin ? t('admin.world.open') : t('admin.world.closed') }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.tiles { display: grid; gap: .6rem; grid-template-columns: repeat(auto-fill, minmax(10rem, 1fr)); margin-bottom: 1.2rem; }
.tile { display: grid; gap: .15rem; padding: .9rem 1rem; background: var(--panel); border: 1px solid var(--line); border-radius: 12px; box-shadow: var(--shadow-sm); }
.tile strong { font-size: 1.9rem; font-family: var(--display-font); color: #4e1208; }
</style>
