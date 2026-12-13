<script setup lang="ts">
interface Member { id: number; name: string }
interface Conversation { id: number; subject: string; members: Member[]; lastMessageAt: string; unread: boolean; lastAuthor: string | null }

const route = useRoute()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const { t, locale } = useI18n()
const list = ref<Conversation[] | null>(null)
const error = ref<unknown>(null)

onMounted(async () => {
  try {
    list.value = await api<Conversation[]>(`/api/worlds/${worldId.value}/conversations`)
  } catch (e) {
    error.value = e
  }
})

function others(c: Conversation) {
  return c.members.filter(m => m.id !== village.value?.playerId).map(m => m.name).join(', ') || t('messages.onlyYou')
}

function when(iso: string) {
  return new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}
</script>

<template>
  <section>
    <div class="head">
      <h1>{{ t('messages.title') }}</h1>
      <NuxtLink :to="`/village/${route.params.id}/messages/new`" class="button">✎ {{ t('messages.new') }}</NuxtLink>
    </div>
    <FormErrors :error="error" />
    <p v-if="list && !list.length" class="muted">{{ t('messages.empty') }}</p>
    <ul v-else-if="list" class="conv-list">
      <li v-for="c in list" :key="c.id">
        <NuxtLink :to="`/village/${route.params.id}/messages/${c.id}`" class="conv-row" :class="{ 'is-unread': c.unread }">
          <span class="dot" :class="{ on: c.unread }" />
          <span class="main">
            <span class="subject">{{ c.subject }}</span>
            <small class="muted">{{ others(c) }}</small>
          </span>
          <small class="muted">{{ when(c.lastMessageAt) }}</small>
        </NuxtLink>
      </li>
    </ul>
  </section>
</template>

<style scoped>
.head { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; }
.head h1 { margin: 0; }
.conv-list { list-style: none; padding: 0; display: grid; gap: 0; margin: .9rem 0 0; background: var(--panel); border: 1px solid var(--line); border-radius: var(--radius-sm); box-shadow: var(--shadow-sm); overflow: hidden; }
.conv-row { display: flex; gap: .75rem; align-items: center; text-decoration: none; color: inherit; padding: .7rem .9rem; border-bottom: 1px solid var(--line); transition: background .12s; }
.conv-list li:last-child .conv-row { border-bottom: 0; }
.conv-row:hover { background: var(--tint); }
.conv-row.is-unread { background: #fff8ea; }
.main { flex: 1; min-width: 0; display: grid; }
.subject { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.conv-row.is-unread .subject { font-weight: 700; }
.dot { width: .6rem; height: .6rem; border-radius: 50%; flex: none; background: var(--line); }
.dot.on { background: var(--danger); box-shadow: 0 0 0 3px rgba(176, 35, 26, .15); }
</style>
