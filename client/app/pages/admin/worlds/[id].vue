<script setup lang="ts">
import type { AdminWorld, PlayerRow, WorldSettings } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
const { t, locale } = useI18n()
const route = useRoute()
const id = route.params.id as string
const world = ref<AdminWorld | null>(null)
const form = ref<WorldSettings | null>(null)
const versions = ref<string[]>([])
const error = ref<unknown>(null)
const saved = ref(false)
const saving = ref(false)
const players = ref<PlayerRow[]>([])
const q = ref('')
const renaming = reactive<Record<number, string>>({})
const playerError = ref<unknown>(null)
const filling = ref(false)
const filled = ref<{ barbarian: number; bonus: number } | null>(null)

async function fill() {
  filling.value = true
  error.value = null
  filled.value = null
  try {
    filled.value = await api<{ barbarian: number; bonus: number }>(`/api/admin/worlds/${id}/npc-villages`, { method: 'POST' })
    world.value = await api<AdminWorld>(`/api/admin/worlds/${id}`)
  } catch (e) {
    error.value = e
  } finally {
    filling.value = false
  }
}

async function load() {
  try {
    const [w, v] = await Promise.all([api<AdminWorld>(`/api/admin/worlds/${id}`), api<string[]>('/api/admin/balance-versions')])
    world.value = w
    form.value = { ...w.settings }
    versions.value = v
    await search()
  } catch (e) {
    error.value = e
  }
}
onMounted(load)

async function save() {
  if (!form.value) return
  saving.value = true
  error.value = null
  saved.value = false
  try {
    world.value = await api<AdminWorld>(`/api/admin/worlds/${id}`, { method: 'PUT', body: form.value })
    form.value = { ...world.value.settings }
    saved.value = true
  } catch (e) {
    error.value = e
  } finally {
    saving.value = false
  }
}

async function search() {
  playerError.value = null
  try {
    players.value = await api<PlayerRow[]>(`/api/admin/worlds/${id}/players?q=${encodeURIComponent(q.value)}`)
  } catch (e) {
    playerError.value = e
  }
}

async function rename(p: PlayerRow) {
  playerError.value = null
  try {
    const row = await api<PlayerRow>(`/api/admin/players/${p.id}/name`, { method: 'PUT', body: { name: renaming[p.id] } })
    Object.assign(p, row)
    delete renaming[p.id]
  } catch (e) {
    playerError.value = e
  }
}
const date = (iso: string) => new Date(iso).toLocaleDateString(locale.value)
</script>

<template>
  <div>
    <NuxtLink to="/admin/worlds">← {{ t('admin.nav.worlds') }}</NuxtLink>
    <FormErrors :error="error" />
    <template v-if="world && form">
      <h1>{{ world.settings.name }}</h1>
      <p v-if="world.purgedAt" class="error">{{ t('admin.world.purged', { date: new Date(world.purgedAt).toLocaleString(locale) }) }}</p>
      <p class="muted">
        {{ t('admin.world.players') }}: {{ world.stats.players }} ·
        {{ t('admin.world.villages') }}: {{ world.stats.villages }} ·
        {{ t('admin.world.abandoned') }}: {{ world.stats.abandoned }} ·
        {{ t('admin.world.bonusVillages') }}: {{ world.stats.bonus }}
      </p>
      <div class="fill">
        <button type="button" class="secondary" :disabled="filling" @click="fill">{{ t('admin.world.fillNpc') }}</button>
        <small class="muted">{{ t('admin.world.fillNpcHint') }}</small>
        <p v-if="filled" class="ok">✓ {{ t('admin.world.filled', { barbarian: filled.barbarian, bonus: filled.bonus }) }}</p>
      </div>
      <AdminWorldForm v-model="form" :versions="versions" :populated="world.stats.villages > 0" :saving="saving" @submit="save">
        <p v-if="saved" class="ok">✓ {{ t('admin.saved') }}</p>
      </AdminWorldForm>

      <h2 class="section">{{ t('admin.world.playerList') }}</h2>
      <form class="search" @submit.prevent="search">
        <input v-model="q" type="search" :placeholder="t('admin.searchPlayers')">
        <button type="submit">{{ t('admin.search') }}</button>
      </form>
      <FormErrors :error="playerError" />
      <div class="scroll">
        <div class="table-scroll">
          <table class="admin-table">
            <thead><tr><th>{{ t('admin.player.name') }}</th><th>{{ t('admin.account.email') }}</th><th>{{ t('admin.world.villages') }}</th><th>{{ t('profile.points') }}</th><th>{{ t('admin.player.joined') }}</th><th /></tr></thead>
            <tbody>
              <tr v-for="p in players" :key="p.id">
                <td>
                  <form v-if="renaming[p.id] !== undefined" class="inline" @submit.prevent="rename(p)">
                    <input v-model="renaming[p.id]" type="text" maxlength="24" required>
                    <button type="submit">{{ t('admin.save') }}</button>
                    <button type="button" class="secondary" @click="delete renaming[p.id]">{{ t('admin.cancel') }}</button>
                  </form>
                  <span v-else>{{ p.name }}</span>
                </td>
                <td><NuxtLink :to="`/admin/accounts/${p.accountId}`">{{ p.accountEmail }}</NuxtLink></td>
                <td>{{ p.villages }}</td>
                <td>{{ p.points.toLocaleString() }}</td>
                <td>{{ date(p.createdAt) }}</td>
                <td><button v-if="renaming[p.id] === undefined" type="button" class="secondary" @click="renaming[p.id] = p.name">{{ t('admin.player.rename') }}</button></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.section { margin-top: 1.5rem; }
.search { display: flex; gap: .5rem; grid-template-columns: none; margin-bottom: .5rem; }
.search input { flex: 1; }
.inline { display: flex; gap: .3rem; flex-wrap: wrap; }
.inline input { width: 10rem; }
.scroll { overflow-x: auto; }
.fill { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; margin-bottom: 1rem; }
.ok { color: var(--good); font-weight: 700; margin: 0; }
</style>
