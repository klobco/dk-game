<script setup lang="ts">
import { THREADS_PAGE, type ForumPage } from '~/utils/tribe'

// Threads of one forum, pinned first, then the newest posts; a form for a new thread.
const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const { worldId } = useTribe()
const forumName = useForumName()
const view = ref<ForumPage | null>(null)
const error = ref<unknown>(null)
const busy = ref(false)
const writing = ref(false)
const title = ref('')
const body = ref('')
const page = computed(() => Math.max(0, Number(route.query.page ?? 0) || 0))
const pages = computed(() => Math.max(1, Math.ceil((view.value?.total ?? 0) / THREADS_PAGE)))
const base = computed(() => `/village/${route.params.id}/tribe/forum`)
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })

async function load() {
  try {
    view.value = await api<ForumPage>(`/api/worlds/${worldId.value}/tribe/forums/${route.params.forumId}?page=${page.value}`)
    error.value = null
  } catch (e) {
    error.value = e
  }
}

async function create() {
  busy.value = true
  try {
    const created = await api<{ id: number }>(`/api/worlds/${worldId.value}/tribe/forums/${route.params.forumId}/threads`, { method: 'POST', body: { title: title.value, body: body.value } })
    await router.push(`${base.value}/thread/${created.id}`)
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="forum">
    <p class="crumbs"><NuxtLink :to="base" class="game-link">{{ t('tribe.tab.forum') }}</NuxtLink> › <strong v-if="view">{{ forumName(view.forum) }}</strong></p>
    <FormErrors :error="error" />
    <template v-if="view">
      <button v-if="!writing" type="button" @click="writing = true">✎ {{ t('tribe.forum.newThread') }}</button>
      <form v-else class="new" @submit.prevent="create">
        <label>{{ t('tribe.forum.title') }} <input v-model="title" maxlength="100" required /></label>
        <MessageComposer v-model="body" :world-id="worldId" :rows="8" />
        <span class="row">
          <button type="submit" :disabled="busy">{{ t('tribe.forum.post') }}</button>
          <button type="button" class="secondary" @click="writing = false">{{ t('tribe.cancel') }}</button>
        </span>
      </form>

      <p v-if="!view.threads.length" class="muted">{{ t('tribe.forum.empty') }}</p>
      <table v-else class="table">
        <thead><tr><th>{{ t('tribe.forum.thread') }}</th><th>{{ t('tribe.forum.author') }}</th><th>{{ t('tribe.forum.lastPost') }}</th><th>{{ t('tribe.forum.replies') }}</th></tr></thead>
        <tbody>
          <tr v-for="th in view.threads" :key="th.id" :class="{ 'is-unread': th.unread }">
            <td>
              <span v-if="th.pinned" class="flag" :title="t('tribe.forum.pinned')">📌</span>
              <span v-if="th.locked" class="flag" :title="t('tribe.forum.locked')">🔒</span>
              <NuxtLink :to="`${base}/thread/${th.id}${th.unread ? '?page=-1' : ''}`" class="game-link">{{ th.title }}</NuxtLink>
              <span v-if="th.unread" class="new-tag">{{ t('tribe.forum.new') }}</span>
            </td>
            <td class="small">{{ th.authorName }}<br><span class="muted">{{ when(th.createdAt) }}</span></td>
            <td class="small">{{ th.lastAuthor }}<br><span class="muted">{{ when(th.lastPostAt) }}</span></td>
            <td>{{ th.posts - 1 }}</td>
          </tr>
        </tbody>
      </table>
      <nav v-if="pages > 1" class="pager">
        <NuxtLink v-for="p in pages" :key="p" :to="{ query: { page: p - 1 } }" :class="{ current: p - 1 === page }">{{ p }}</NuxtLink>
      </nav>
    </template>
  </div>
</template>

<style scoped>
.forum { display: grid; gap: .7rem; }
.forum > button { justify-self: start; }
.crumbs { margin: 0; }
.table { width: 100%; border-collapse: separate; border-spacing: 0; background: var(--panel); }
.table th, .table td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); vertical-align: top; }
tr.is-unread a { font-weight: 800; }
.small { font-size: .85rem; }
.flag { margin-right: .2rem; }
.new-tag { margin-left: .4rem; font-size: .75rem; font-weight: 700; color: #fff; background: var(--danger); border-radius: 999px; padding: .05rem .45rem; }
.new { background: var(--panel); border: 1px solid var(--line); border-radius: var(--radius-sm); padding: .8rem; }
.row { display: flex; gap: .4rem; }
.pager { display: flex; gap: .4rem; justify-content: center; }
.pager a.current { font-weight: 800; text-decoration: none; color: var(--ink); }
</style>
