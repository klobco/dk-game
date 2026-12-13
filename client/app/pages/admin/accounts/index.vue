<script setup lang="ts">
import type { AccountRow } from '~/utils/admin'

definePageMeta({ layout: 'admin' })
const { t, locale } = useI18n()
const q = ref('')
const page = ref(0)
const rows = ref<AccountRow[]>([])
const error = ref<unknown>(null)

async function search(p = 0) {
  error.value = null
  try {
    rows.value = await api<AccountRow[]>(`/api/admin/accounts?q=${encodeURIComponent(q.value)}&page=${p}`)
    page.value = p
  } catch (e) {
    error.value = e
  }
}
onMounted(() => search())
const date = (iso: string) => new Date(iso).toLocaleDateString(locale.value)
</script>

<template>
  <div>
    <h1>{{ t('admin.nav.accounts') }}</h1>
    <form class="search" @submit.prevent="search(0)">
      <input v-model="q" type="search" :placeholder="t('admin.searchAccounts')">
      <button type="submit">{{ t('admin.search') }}</button>
    </form>
    <FormErrors :error="error" />
    <div class="scroll">
      <div class="table-scroll">
        <table class="admin-table">
          <thead><tr><th>#</th><th>{{ t('admin.account.email') }}</th><th>{{ t('admin.account.players') }}</th><th>{{ t('admin.account.role') }}</th><th>{{ t('admin.account.created') }}</th><th>{{ t('admin.account.status') }}</th></tr></thead>
          <tbody>
            <tr v-for="a in rows" :key="a.id">
              <td>{{ a.id }}</td>
              <td><NuxtLink :to="`/admin/accounts/${a.id}`">{{ a.email }}</NuxtLink></td>
              <td>{{ a.playerNames.join(', ') || '—' }}</td>
              <td><span :class="{ admin: a.role === 'ADMIN' }">{{ t(`admin.role.${a.role}`) }}</span></td>
              <td>{{ date(a.createdAt) }}</td>
              <td><span v-if="a.banned" class="banned">{{ t('admin.account.banned') }}</span><span v-else class="muted">{{ t('admin.account.active') }}</span></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
    <div class="pager">
      <button type="button" class="secondary" :disabled="page === 0" @click="search(page - 1)">← {{ t('admin.prev') }}</button>
      <span class="muted">{{ page + 1 }}</span>
      <button type="button" class="secondary" :disabled="rows.length < 50" @click="search(page + 1)">{{ t('admin.next') }} →</button>
    </div>
  </div>
</template>

<style scoped>
.search { display: flex; gap: .5rem; margin-bottom: .5rem; }
.search input { flex: 1; }
.scroll { overflow-x: auto; }
.banned { color: var(--danger); font-weight: 700; }
.admin { color: #4e1208; font-weight: 700; }
.pager { display: flex; gap: .6rem; align-items: center; margin-top: .6rem; }
</style>
