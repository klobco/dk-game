<script setup lang="ts">
import type { TribeProfile } from '~/utils/tribe'

// A tribe as every player sees it: numbers, description, members, and a way to apply.
const route = useRoute()
const { t, locale } = useI18n()
const { village } = useVillageState()
const worldId = computed(() => village.value?.worldId ?? 1)
const profile = ref<TribeProfile | null>(null)
const error = ref<unknown>(null)
const text = ref('')
const busy = ref(false)
const path = computed(() => `/api/worlds/${worldId.value}/tribes/${route.params.tribeId}`)
const when = (iso: string) => new Date(iso).toLocaleDateString(locale.value)

async function send(method: 'GET' | 'POST' | 'DELETE', suffix = '', body?: unknown) {
  busy.value = true
  try {
    profile.value = await api<TribeProfile>(path.value + suffix, { method, body })
    error.value = null
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}

onMounted(() => send('GET'))
</script>

<template>
  <section class="tribe-profile">
    <FormErrors :error="error" />
    <template v-if="profile">
      <h1>{{ profile.name }} <small class="muted">[{{ profile.tag }}]</small></h1>
      <div class="cols">
        <div class="box">
          <h2 class="bar-head head">{{ t('tribe.profile.title') }}</h2>
          <table class="stats">
            <tbody>
              <tr><th>{{ t('tribe.profile.members') }}</th><td>{{ profile.memberCount }}</td></tr>
              <tr><th>{{ t('tribe.profile.points') }}</th><td>{{ profile.points.toLocaleString() }}</td></tr>
              <tr><th>{{ t('tribe.profile.rank') }}</th><td>{{ profile.rank }}.</td></tr>
              <tr><th>{{ t('tribe.profile.founded') }}</th><td>{{ when(profile.createdAt) }}</td></tr>
            </tbody>
          </table>
          <div class="pad">
            <NuxtLink v-if="profile.mine" :to="`/village/${route.params.id}/tribe`" class="game-link">{{ t('tribe.profile.yours') }}</NuxtLink>
            <p v-else-if="profile.invited" class="muted">{{ t('tribe.profile.invited') }} <NuxtLink :to="`/village/${route.params.id}/tribe`" class="game-link">{{ t('tribe.profile.answer') }}</NuxtLink></p>
            <template v-else-if="profile.applied">
              <p class="muted">{{ t('tribe.profile.applied') }}</p>
              <button type="button" class="secondary" :disabled="busy" @click="send('DELETE', '/application')">{{ t('tribe.profile.withdraw') }}</button>
            </template>
            <form v-else-if="profile.canApply" @submit.prevent="send('POST', '/application', { text })">
              <label>{{ t('tribe.profile.applyText') }} <textarea v-model="text" rows="3" maxlength="500" /></label>
              <button type="submit" :disabled="busy">{{ t('tribe.profile.apply') }}</button>
            </form>
            <p v-else-if="!profile.applicationsOpen" class="muted">{{ t('tribe.profile.inviteOnly') }}</p>
          </div>
        </div>
        <div class="box">
          <h2 class="bar-head head">{{ t('tribe.profile.description') }}</h2>
          <div class="pad">
            <RichText v-if="profile.description" :body="profile.description" :world-id="worldId" />
            <p v-else class="muted">{{ t('tribe.profile.noDescription') }}</p>
          </div>
        </div>
      </div>
      <h2 class="bar-head head top">{{ t('tribe.tab.members') }}</h2>
      <table class="table">
        <thead><tr><th>#</th><th>{{ t('tribe.members.name') }}</th><th>{{ t('tribe.members.role') }}</th><th>{{ t('tribe.members.points') }}</th><th>{{ t('tribe.members.villages') }}</th></tr></thead>
        <tbody>
          <tr v-for="(m, i) in profile.members" :key="m.playerId">
            <td>{{ i + 1 }}</td>
            <td><PlayerLink :name="m.name" :id="m.playerId" /></td>
            <td>{{ t(`tribe.role.${m.role}`) }}</td>
            <td>{{ m.points.toLocaleString() }}</td>
            <td>{{ m.villages }}</td>
          </tr>
        </tbody>
      </table>
    </template>
  </section>
</template>

<style scoped>
.tribe-profile h1 { margin-top: 0; }
.cols { display: grid; gap: 1rem; }
@media (min-width: 800px) { .cols { grid-template-columns: 1fr 1fr; align-items: start; } }
.box { background: var(--panel); border: 1px solid var(--line); border-radius: 4px; }
.head { margin: 0; padding: .3rem .5rem; font-size: 1rem; font-style: normal; }
.head.top { margin-top: 1rem; }
.pad { padding: .5rem; }
.pad p { margin: 0 0 .4rem; }
.stats, .table { width: 100%; border-collapse: collapse; }
.stats th, .stats td, .table th, .table td { text-align: left; padding: .3rem .5rem; border-bottom: 1px solid var(--line); }
.stats th { width: 45%; font-weight: 600; background: none; }
.table { background: var(--panel); }
</style>
