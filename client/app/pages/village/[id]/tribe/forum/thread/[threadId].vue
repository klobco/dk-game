<script setup lang="ts">
import { quoteOf } from '~/utils/bbcode'
import { POSTS_PAGE, type ForumPost, type ThreadPage } from '~/utils/tribe'

// One thread: posts oldest first, a reply box, editing own posts; leaders pin, lock and delete.
const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const confirm = useConfirm()
const { worldId } = useTribe()
const forumName = useForumName()
const { tags, resolve } = useTagResolver(() => worldId.value)
const view = ref<ThreadPage | null>(null)
const error = ref<unknown>(null)
const busy = ref(false)
const reply = ref('')
const editing = ref<{ id: number; body: string } | null>(null)
const pages = computed(() => Math.max(1, Math.ceil((view.value?.total ?? 0) / POSTS_PAGE)))
const forumBase = computed(() => `/village/${route.params.id}/tribe/forum`)
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })

async function load(page = Number(route.query.page ?? 0) || 0) {
  try {
    view.value = await api<ThreadPage>(`/api/worlds/${worldId.value}/tribe/threads/${route.params.threadId}?page=${page}`)
    error.value = null
    resolve(view.value.posts.map(p => p.body))
  } catch (e) {
    error.value = e
  }
}

async function call(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown) {
  busy.value = true
  try {
    await api(`/api/worlds/${worldId.value}/tribe${path}`, { method, body })
    error.value = null
    return true
  } catch (e) {
    error.value = e
    return false
  } finally {
    busy.value = false
  }
}

async function send() {
  if (await call('POST', `/threads/${route.params.threadId}/posts`, { body: reply.value })) {
    reply.value = ''
    await load(-1)
  }
}

async function saveEdit() {
  const e = editing.value
  if (e && await call('PUT', `/posts/${e.id}`, { body: e.body })) {
    editing.value = null
    await load(view.value?.page ?? 0)
  }
}

async function removePost(p: ForumPost, first: boolean) {
  if (!(await confirm({ text: t(first ? 'tribe.forum.deleteThreadConfirm' : 'tribe.forum.deletePostConfirm'), danger: true }))) return
  if (await call('DELETE', `/posts/${p.id}`)) {
    if (first) await router.push(`${forumBase.value}/${view.value?.forumId}`)
    else await load(view.value?.page ?? 0)
  }
}

async function toggle(field: 'pinned' | 'locked') {
  const th = view.value?.thread
  if (th && await call('PUT', `/threads/${th.id}`, { [field]: !th[field] })) await load(view.value?.page ?? 0)
}

function quote(p: ForumPost) {
  reply.value += quoteOf(p.authorName, p.body)
}

const isFirst = (p: ForumPost) => view.value?.page === 0 && view.value.posts[0]?.id === p.id

onMounted(() => load())
</script>

<template>
  <div class="thread">
    <FormErrors :error="error" />
    <template v-if="view">
      <p class="crumbs">
        <NuxtLink :to="forumBase" class="game-link">{{ t('tribe.tab.forum') }}</NuxtLink> ›
        <NuxtLink :to="`${forumBase}/${view.forumId}`" class="game-link">{{ forumName({ name: view.forumName, defaultKey: view.forumKey }) }}</NuxtLink>
      </p>
      <h2 class="title">
        <span v-if="view.thread.pinned">📌</span><span v-if="view.thread.locked">🔒</span> {{ view.thread.title }}
      </h2>
      <div v-if="view.canManage" class="row">
        <button type="button" class="secondary" :disabled="busy" @click="toggle('pinned')">{{ view.thread.pinned ? t('tribe.forum.unpin') : t('tribe.forum.pin') }}</button>
        <button type="button" class="secondary" :disabled="busy" @click="toggle('locked')">{{ view.thread.locked ? t('tribe.forum.unlock') : t('tribe.forum.lock') }}</button>
      </div>

      <article v-for="p in view.posts" :key="p.id" class="post">
        <header class="bar-head">
          <strong><PlayerLink :name="p.authorName" :id="p.authorId" /></strong>
          <span class="muted small">{{ when(p.createdAt) }}<template v-if="p.editedAt"> · {{ t('tribe.forum.edited', { date: when(p.editedAt) }) }}</template></span>
          <span class="acts">
            <button v-if="view.canReply" type="button" class="link" @click="quote(p)">{{ t('messages.quote') }}</button>
            <template v-if="p.canEdit">
              <button type="button" class="link" @click="editing = { id: p.id, body: p.body }">{{ t('tribe.edit') }}</button>
              <button type="button" class="link" @click="removePost(p, isFirst(p))">{{ t('tribe.forum.delete') }}</button>
            </template>
          </span>
        </header>
        <form v-if="editing?.id === p.id" class="pad" @submit.prevent="saveEdit">
          <MessageComposer v-model="editing.body" :world-id="worldId" :rows="6" />
          <span class="row">
            <button type="submit" :disabled="busy">{{ t('tribe.save') }}</button>
            <button type="button" class="secondary" @click="editing = null">{{ t('tribe.cancel') }}</button>
          </span>
        </form>
        <div v-else class="pad"><MessageBody :body="p.body" :tags="tags" /></div>
      </article>

      <nav v-if="pages > 1" class="pager">
        <button v-for="n in pages" :key="n" type="button" class="secondary" :class="{ current: n - 1 === view.page }" @click="load(n - 1)">{{ n }}</button>
      </nav>

      <form v-if="view.canReply" class="reply" @submit.prevent="send">
        <h3 class="bar-head head">{{ t('tribe.forum.reply') }}</h3>
        <MessageComposer v-model="reply" :world-id="worldId" :rows="6" />
        <button type="submit" :disabled="busy || !reply.trim()">{{ t('tribe.forum.post') }}</button>
      </form>
      <p v-else class="muted">🔒 {{ t('tribe.forum.lockedHint') }}</p>
    </template>
  </div>
</template>

<style scoped>
.thread { display: grid; gap: .7rem; }
.crumbs { margin: 0; }
.title { margin: 0; font-style: normal; }
.row { display: flex; gap: .4rem; }
.post { background: var(--panel); border: 1px solid var(--line); border-radius: var(--radius-sm); box-shadow: var(--shadow-sm); overflow: hidden; }
.post header { display: flex; flex-wrap: wrap; gap: .3rem .7rem; align-items: baseline; padding: .3rem .5rem; }
.acts { margin-left: auto; display: flex; gap: .6rem; }
.small { font-size: .85rem; }
.pad { padding: .5rem .6rem; }
.reply { background: var(--panel); border: 1px solid var(--line); border-radius: var(--radius-sm); padding: 0 0 .7rem; box-shadow: var(--shadow-sm); overflow: hidden; }
.reply > :not(.head) { margin: 0 .6rem; }
.reply button { justify-self: start; }
.head { margin: 0; padding: .55rem .8rem; font-size: 1.02rem; font-style: normal; }
.pager { display: flex; gap: .3rem; justify-content: center; }
.pager .current { font-weight: 800; outline: 2px solid var(--accent); }
</style>
