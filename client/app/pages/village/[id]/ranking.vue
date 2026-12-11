<script setup lang="ts">
interface Entry { rank: number; playerId: number; name: string; points: number; villages: number }
interface Ranking { page: number; pageSize: number; totalPlayers: number; me: Entry; players: Entry[] }
interface TribeEntry { rank: number; tribeId: number; tag: string; name: string; members: number; points: number }
interface TribeRanking { page: number; pageSize: number; total: number; mine: TribeEntry | null; tribes: TribeEntry[] }

const route = useRoute()
const { village } = useVillageState()
const router = useRouter()
const { t } = useI18n()
const ranking = ref<Ranking | null>(null)
const tribes = ref<TribeRanking | null>(null)
const error = ref<unknown>(null)
const page = computed(() => Math.max(0, Number(route.query.page ?? 0) || 0))
const tab = computed(() => (route.query.tab === 'tribes' ? 'tribes' : 'players'))
const worldId = computed(() => village.value?.worldId ?? 1)

async function load() {
  try {
    if (tab.value === 'tribes') tribes.value = await api<TribeRanking>(`/api/worlds/${worldId.value}/tribe-ranking?page=${page.value}`)
    else ranking.value = await api<Ranking>(`/api/worlds/${worldId.value}/ranking?page=${page.value}`)
  } catch (e) {
    error.value = e
  }
}

function go(p: number) {
  router.replace({ query: { ...route.query, page: p } })
}

const pages = computed(() => {
  const r = tab.value === 'tribes' ? tribes.value : ranking.value
  if (!r) return 1
  const total = 'total' in r ? r.total : r.totalPlayers
  return Math.max(1, Math.ceil(total / r.pageSize))
})

watch([page, tab], load)
onMounted(load)
</script>

<template>
  <section>
    <h1>{{ t('ranking.title') }}</h1>
    <nav class="tabs">
      <NuxtLink :to="{ query: { tab: 'players' } }" :class="{ active: tab === 'players' }">{{ t('ranking.players') }}</NuxtLink>
      <NuxtLink :to="{ query: { tab: 'tribes' } }" :class="{ active: tab === 'tribes' }">{{ t('ranking.tribes') }}</NuxtLink>
    </nav>
    <FormErrors :error="error" />
    <template v-if="tab === 'players' && ranking">
      <p class="card me">{{ t('ranking.yourRank', { rank: ranking.me.rank, total: ranking.totalPlayers, points: ranking.me.points }) }}</p>
      <table class="ranking">
        <thead>
          <tr><th>#</th><th>{{ t('ranking.player') }}</th><th>{{ t('ranking.points') }}</th><th>{{ t('ranking.villages') }}</th></tr>
        </thead>
        <tbody>
          <tr v-for="e in ranking.players" :key="e.playerId" :class="{ mine: e.playerId === ranking.me.playerId }">
            <td>{{ e.rank }}</td>
            <td><NuxtLink :to="`/village/${route.params.id}/player/${e.playerId}`">{{ e.name }}</NuxtLink></td>
            <td>{{ e.points.toLocaleString() }}</td>
            <td>{{ e.villages }}</td>
          </tr>
        </tbody>
      </table>
    </template>
    <template v-if="tab === 'tribes' && tribes">
      <p v-if="tribes.mine" class="card me">{{ t('ranking.yourTribe', { rank: tribes.mine.rank, total: tribes.total, points: tribes.mine.points }) }}</p>
      <p v-if="!tribes.tribes.length" class="muted">{{ t('ranking.noTribes') }}</p>
      <table v-else class="ranking">
        <thead>
          <tr><th>#</th><th>{{ t('ranking.tribe') }}</th><th>{{ t('ranking.tag') }}</th><th>{{ t('ranking.points') }}</th><th>{{ t('ranking.members') }}</th></tr>
        </thead>
        <tbody>
          <tr v-for="e in tribes.tribes" :key="e.tribeId" :class="{ mine: e.tribeId === tribes.mine?.tribeId }">
            <td>{{ e.rank }}</td>
            <td><NuxtLink :to="`/village/${route.params.id}/tribes/${e.tribeId}`">{{ e.name }}</NuxtLink></td>
            <td>{{ e.tag }}</td>
            <td>{{ e.points.toLocaleString() }}</td>
            <td>{{ e.members }}</td>
          </tr>
        </tbody>
      </table>
    </template>
    <nav v-if="pages > 1" class="pager">
      <button type="button" class="secondary" :disabled="page === 0" @click="go(page - 1)">◀</button>
      <span>{{ page + 1 }} / {{ pages }}</span>
      <button type="button" class="secondary" :disabled="page + 1 >= pages" @click="go(page + 1)">▶</button>
    </nav>
  </section>
</template>

<style scoped>
.ranking { width: 100%; border-collapse: collapse; background: var(--panel); }
.ranking th, .ranking td { text-align: left; padding: .45rem .5rem; border-bottom: 1px solid var(--line); }
.ranking tr.mine { background: #f3e2b5; font-weight: 700; }
.pager { display: flex; gap: 1rem; align-items: center; justify-content: center; margin-top: 1rem; }
.tabs { display: flex; gap: .2rem; margin-bottom: .8rem; border-bottom: 2px solid var(--line); }
.tabs a { padding: .35rem .8rem; text-decoration: none; font-weight: 700; color: #3b2210; border-radius: 4px 4px 0 0; background: rgba(255, 250, 235, .5); }
.tabs a.active { background: var(--accent); color: var(--accent-ink); }
</style>
