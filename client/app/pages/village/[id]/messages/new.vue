<script setup lang="ts">
const route = useRoute()
const router = useRouter()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const { t } = useI18n()

const to = ref(typeof route.query.to === 'string' ? route.query.to : '')
// The movement dialog opens this with a prefilled support request.
const subject = ref(typeof route.query.subject === 'string' ? route.query.subject : '')
const body = ref(typeof route.query.body === 'string' ? route.query.body : '')
const error = ref<unknown>(null)
const sending = ref(false)

async function send() {
  error.value = null
  sending.value = true
  try {
    const recipients = to.value.split(/[,;]/).map(s => s.trim()).filter(Boolean)
    const res = await api<{ id: number }>(`/api/worlds/${worldId.value}/conversations`, {
      method: 'POST', body: { to: recipients, subject: subject.value, body: body.value },
    })
    await router.replace(`/village/${route.params.id}/messages/${res.id}`)
  } catch (e) {
    error.value = e
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <section class="new-message">
    <NuxtLink :to="`/village/${route.params.id}/messages`" class="muted">← {{ t('messages.title') }}</NuxtLink>
    <h1>{{ t('messages.new') }}</h1>
    <form class="form" @submit.prevent="send">
      <label>{{ t('messages.to') }}
        <NameSuggest v-model="to" kind="player" multiple :maxlength="500" :placeholder="t('messages.toHint')" required />
      </label>
      <label>{{ t('messages.subject') }}
        <input v-model="subject" type="text" maxlength="100" required>
      </label>
      <MessageComposer v-model="body" :world-id="worldId" :rows="8" />
      <FormErrors :error="error" />
      <button type="submit" :disabled="sending || !body.trim()">{{ t('messages.send') }}</button>
    </form>
  </section>
</template>

<style scoped>
.form { display: grid; gap: .6rem; max-width: 760px; }
.form label { display: grid; gap: .2rem; font-weight: 600; }
.form button[type=submit] { justify-self: start; }
</style>
