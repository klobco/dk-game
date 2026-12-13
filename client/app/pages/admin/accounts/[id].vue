<script setup lang="ts">
import type { AccountRow, LogEntry, PlayerRow } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
interface Detail { account: AccountRow; players: PlayerRow[] }
const { t, locale } = useI18n()
const route = useRoute()
const { me } = useAuth()
const id = Number(route.params.id)
const detail = ref<Detail | null>(null)
const log = ref<LogEntry[]>([])
const error = ref<unknown>(null)
const done = ref('')
const ban = reactive({ reason: '', days: '' as string | number })
const password = ref('')
const self = computed(() => me.value?.id === id)

async function load() {
  try {
    detail.value = await api<Detail>(`/api/admin/accounts/${id}`)
    log.value = await api<LogEntry[]>(`/api/admin/log?targetType=account&targetId=${id}`)
  } catch (e) {
    error.value = e
  }
}
onMounted(load)

async function run(key: string, call: () => Promise<unknown>) {
  error.value = null
  done.value = ''
  try {
    await call()
    done.value = key
    await load()
  } catch (e) {
    error.value = e
  }
}

const doBan = () => run('banned', () => api(`/api/admin/accounts/${id}/ban`, {
  method: 'POST', body: { reason: ban.reason, days: ban.days === '' ? null : Number(ban.days) },
}))
const doUnban = () => run('unbanned', () => api(`/api/admin/accounts/${id}/unban`, { method: 'POST' }))
const setRole = (role: string) => run('role', () => api(`/api/admin/accounts/${id}/role`, { method: 'PUT', body: { role } }))
const setPassword = () => run('password', async () => {
  await api(`/api/admin/accounts/${id}/password`, { method: 'PUT', body: { password: password.value } })
  password.value = ''
})

const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
</script>

<template>
  <div>
    <NuxtLink to="/admin/accounts">← {{ t('admin.nav.accounts') }}</NuxtLink>
    <FormErrors :error="error" />
    <p v-if="done" class="ok">✓ {{ t(`admin.done.${done}`) }}</p>
    <template v-if="detail">
      <h1>{{ detail.account.email }}</h1>
      <div class="table-scroll">
        <table class="admin-table facts">
          <tbody>
            <tr><th>#</th><td>{{ detail.account.id }}</td></tr>
            <tr><th>{{ t('admin.account.role') }}</th><td>{{ t(`admin.role.${detail.account.role}`) }}</td></tr>
            <tr><th>{{ t('admin.account.created') }}</th><td>{{ when(detail.account.createdAt) }}</td></tr>
            <tr><th>{{ t('admin.account.language') }}</th><td>{{ detail.account.locale }}</td></tr>
            <tr>
              <th>{{ t('admin.account.status') }}</th>
              <td>
                <template v-if="detail.account.banned">
                  <strong class="banned">{{ t('admin.account.banned') }}</strong>
                  · {{ detail.account.bannedUntil ? t('admin.account.until', { date: when(detail.account.bannedUntil) }) : t('admin.account.forever') }}
                  · {{ detail.account.banReason }}
                </template>
                <span v-else>{{ t('admin.account.active') }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <h2>{{ t('admin.account.players') }}</h2>
      <p v-if="!detail.players.length" class="muted">—</p>
      <div class="table-scroll" v-else>
        <table class="admin-table">
          <thead><tr><th>{{ t('admin.player.name') }}</th><th>{{ t('admin.player.world') }}</th><th>{{ t('admin.world.villages') }}</th><th>{{ t('profile.points') }}</th></tr></thead>
          <tbody>
            <tr v-for="p in detail.players" :key="p.id">
              <td>{{ p.name }}</td>
              <td><NuxtLink :to="`/admin/worlds/${p.worldId}`">{{ p.worldName }}</NuxtLink></td>
              <td>{{ p.villages }}</td>
              <td>{{ p.points.toLocaleString() }}</td>
            </tr>
          </tbody>
        </table>
      </div>

      <h2>{{ t('admin.account.actions') }}</h2>
      <p v-if="self" class="muted">{{ t('admin.account.selfHint') }}</p>
      <div class="actions">
        <form v-if="!detail.account.banned && !self" class="box" @submit.prevent="doBan">
          <h3>{{ t('admin.account.ban') }}</h3>
          <label>{{ t('admin.account.reason') }}<input v-model="ban.reason" type="text" maxlength="300" required></label>
          <label>{{ t('admin.account.days') }}<input v-model="ban.days" type="number" min="1" max="3650" :placeholder="t('admin.account.forever')"></label>
          <button type="submit">{{ t('admin.account.ban') }}</button>
        </form>
        <div v-else-if="detail.account.banned" class="box">
          <h3>{{ t('admin.account.unban') }}</h3>
          <button type="button" @click="doUnban">{{ t('admin.account.unban') }}</button>
        </div>
        <div v-if="!self" class="box">
          <h3>{{ t('admin.account.role') }}</h3>
          <button v-if="detail.account.role !== 'ADMIN'" type="button" class="secondary" @click="setRole('ADMIN')">{{ t('admin.account.makeAdmin') }}</button>
          <button v-else type="button" class="secondary" @click="setRole('PLAYER')">{{ t('admin.account.removeAdmin') }}</button>
        </div>
        <form class="box" @submit.prevent="setPassword">
          <h3>{{ t('admin.account.password') }}</h3>
          <label>{{ t('admin.account.newPassword') }}<input v-model="password" type="text" minlength="8" maxlength="128" required autocomplete="off"></label>
          <button type="submit" class="secondary">{{ t('admin.account.setPassword') }}</button>
        </form>
      </div>

      <h2>{{ t('admin.nav.log') }}</h2>
      <AdminLogTable :entries="log" />
    </template>
  </div>
</template>

<style scoped>
.facts th { width: 12rem; }
.banned { color: var(--danger); }
.ok { color: var(--good); font-weight: 700; }
.actions { display: grid; gap: .8rem; grid-template-columns: repeat(auto-fill, minmax(16rem, 1fr)); margin-bottom: 1rem; }
.box { display: grid; gap: .5rem; align-content: start; padding: .8rem 1rem; }
.box h3 { margin: 0; font-size: 1rem; }
.box button { justify-self: start; }
</style>
