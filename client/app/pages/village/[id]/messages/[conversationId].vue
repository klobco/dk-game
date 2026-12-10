<script setup lang="ts">
import { quoteOf } from '~/utils/bbcode'

interface Member { id: number; name: string }
interface Message { id: number; authorId: number | null; authorName: string | null; body: string; createdAt: string }
interface Conversation { id: number; subject: string; members: Member[]; messages: Message[]; more: boolean }

const route = useRoute()
const router = useRouter()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const { t, locale } = useI18n()
const id = route.params.conversationId as string
const conv = ref<Conversation | null>(null)
const error = ref<unknown>(null)
const reply = ref('')
const sending = ref(false)
const composer = ref<{ append: (s: string) => void } | null>(null)
const { tags, resolve } = useTagResolver(() => worldId.value)

async function load() {
  try {
    conv.value = await api<Conversation>(`/api/conversations/${id}`)
    await resolve(conv.value.messages.map(m => m.body))
  } catch (e) {
    error.value = e
  }
}
onMounted(load)

async function more() {
  const c = conv.value
  const last = c?.messages[c.messages.length - 1]
  if (!c || !last) return
  try {
    const page = await api<Conversation>(`/api/conversations/${id}?before=${last.id}`)
    c.messages.push(...page.messages)
    c.more = page.more
    await resolve(page.messages.map(m => m.body))
  } catch (e) {
    error.value = e
  }
}

async function send() {
  error.value = null
  sending.value = true
  try {
    await api(`/api/conversations/${id}/messages`, { method: 'POST', body: { body: reply.value } })
    reply.value = ''
    await load()
  } catch (e) {
    error.value = e
  } finally {
    sending.value = false
  }
}

async function leave() {
  try {
    await api(`/api/conversations/${id}`, { method: 'DELETE' })
    await router.replace(`/village/${route.params.id}/messages`)
  } catch (e) {
    error.value = e
  }
}

function quote(m: Message) {
  composer.value?.append(quoteOf(m.authorName, m.body))
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function when(iso: string) {
  return new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}
</script>

<template>
  <section class="conversation">
    <NuxtLink :to="`/village/${route.params.id}/messages`" class="muted">← {{ t('messages.title') }}</NuxtLink>
    <FormErrors :error="error" />
    <template v-if="conv">
      <h1>{{ conv.subject }}</h1>
      <p class="members muted">
        {{ t('messages.members') }}:
        <template v-for="(m, i) in conv.members" :key="m.id"><span v-if="i">, </span><PlayerLink :name="m.name" :id="m.id" /></template>
      </p>

      <form class="reply" @submit.prevent="send">
        <MessageComposer ref="composer" v-model="reply" :world-id="worldId" :rows="4" :placeholder="t('messages.replyHint')" />
        <div class="reply-actions">
          <button type="submit" :disabled="sending || !reply.trim()">{{ t('messages.reply') }}</button>
          <button type="button" class="secondary" @click="leave">🗑 {{ t('messages.delete') }}</button>
        </div>
      </form>

      <article v-for="m in conv.messages" :key="m.id" class="msg" :class="{ mine: m.authorId === village?.playerId }">
        <header class="msg-head">
          <PlayerLink :name="m.authorName" :id="m.authorId" />
          <small>{{ when(m.createdAt) }}</small>
          <button type="button" class="link-button" @click="quote(m)">❝ {{ t('messages.quote') }}</button>
        </header>
        <MessageBody :body="m.body" :tags="tags" />
      </article>
      <button v-if="conv.more" type="button" class="secondary" @click="more">{{ t('messages.older') }}</button>
    </template>
  </section>
</template>

<style scoped>
.conversation { display: grid; gap: .6rem; }
.conversation h1 { margin: 0; overflow-wrap: anywhere; }
.members { margin: 0; }
.reply { display: grid; gap: .4rem; }
.reply-actions { display: flex; gap: .5rem; justify-content: space-between; }
.msg { border: 1px solid var(--line); border-radius: 6px; overflow: hidden; background: var(--panel); }
.msg-head { display: flex; align-items: center; gap: .5rem; padding: .3rem .5rem; background: var(--panel); border-bottom: 1px solid var(--line); }
.msg.mine .msg-head { background: #efe3c8; }
.msg-head small { margin-left: auto; color: var(--muted, #6b5a45); }
.msg :deep(.msg-body) { padding: .5rem; }
.link-button, .link-button:hover:not(:disabled) { background: none; border: none; box-shadow: none; text-shadow: none; font-weight: 600; color: var(--accent); padding: 0 .2rem; font-size: .85rem; }
</style>
