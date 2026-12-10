<script setup lang="ts">
interface Entry { rank: number; playerId: number; name: string; points: number; villages: number }
interface Ranking { page: number; pageSize: number; totalPlayers: number; me: Entry; players: Entry[] }

const route = useRoute()
const { village } = useVillageState()
const router = useRouter()
const { t } = useI18n()
const ranking = ref<Ranking | null>(null)
const error = ref<unknown>(null)
const page = computed(() => Math.max(0, Number(route.query.page ?? 0) || 0))

async function load() {
  try {
    ranking.value = await api<Ranking>(`/api/worlds/${village.value?.worldId ?? 1}/ranking?page=${page.value}`)
  } catch (e) {
    error.value = e
  }
}

function go(p: number) {
  router.replace({ query: { ...route.query, page: p } })
}

const pages = computed(() => (ranking.value ? Math.max(1, Math.ceil(ranking.value.totalPlayers / ranking.value.pageSize)) : 1))

watch(page, load)
onMounted(load)
</script>

<template>
  <section>
    <h1>{{ t('ranking.title') }}</h1>
    <FormErrors :error="error" />
    <template v-if="ranking">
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
      <nav v-if="pages > 1" class="pager">
        <button type="button" class="secondary" :disabled="page === 0" @click="go(page - 1)">◀</button>
        <span>{{ page + 1 }} / {{ pages }}</span>
        <button type="button" class="secondary" :disabled="page + 1 >= pages" @click="go(page + 1)">▶</button>
      </nav>
    </template>
  </section>
</template>

<style scoped>
.ranking { width: 100%; border-collapse: collapse; background: var(--panel); }
.ranking th, .ranking td { text-align: left; padding: .45rem .5rem; border-bottom: 1px solid var(--line); }
.ranking tr.mine { background: #f3e2b5; font-weight: 700; }
.pager { display: flex; gap: 1rem; align-items: center; justify-content: center; margin-top: 1rem; }
</style>
