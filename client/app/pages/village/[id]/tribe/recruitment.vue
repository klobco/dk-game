<script setup lang="ts">
// Invites and applications, for trusted members and up. Leaders also open or close applications.
const { t, locale } = useI18n()
const { home, busy, act, can } = useTribe()
const name = ref('')
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
const full = computed(() => {
  const tr = home.value?.tribe
  return tr ? tr.memberCount + (home.value?.invites.length ?? 0) >= tr.maxMembers : false
})

async function invite() {
  if (await act('POST', '/tribe/invites', { name: name.value })) name.value = ''
}
</script>

<template>
  <div v-if="home?.tribe" class="recruitment">
    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.invites.title') }}</h2>
      <p v-if="!home.invites.length" class="muted pad">{{ t('tribe.invites.noneSent') }}</p>
      <ul v-else class="list">
        <li v-for="i in home.invites" :key="i.playerId">
          <PlayerLink :name="i.playerName" :id="i.playerId" />
          <small class="muted">{{ t('tribe.invites.by', { name: i.invitedBy ?? '---', date: when(i.createdAt) }) }}</small>
          <button type="button" class="secondary" :disabled="busy" @click="act('DELETE', `/tribe/invites/${i.playerId}`)">{{ t('tribe.invites.cancel') }}</button>
        </li>
      </ul>
      <p v-if="full" class="pad error">{{ t('tribe.invites.full', { n: home.tribe.maxMembers }) }}</p>
      <form v-else class="pad inline" @submit.prevent="invite">
        <label>{{ t('tribe.invites.player') }} <input v-model="name" maxlength="24" required /></label>
        <button type="submit" :disabled="busy">{{ t('tribe.invites.send') }}</button>
      </form>

      <template v-if="can('manage')">
        <h2 class="bar-head head">{{ t('tribe.recruitment.title') }}</h2>
        <label class="pad check">
          <input type="checkbox" :checked="home.tribe.applicationsOpen" :disabled="busy" @change="act('PUT', '/tribe/recruitment', { applicationsOpen: ($event.target as HTMLInputElement).checked })" />
          {{ t('tribe.recruitment.open') }}
        </label>
      </template>
    </div>

    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.applications.title') }}</h2>
      <p v-if="!home.applications.length" class="muted pad">{{ home.tribe.applicationsOpen ? t('tribe.applications.none') : t('tribe.applications.closed') }}</p>
      <ul v-else class="list">
        <li v-for="a in home.applications" :key="a.playerId" class="application">
          <span><PlayerLink :name="a.playerName" :id="a.playerId" /> <small class="muted">{{ t('map.points', { points: a.points }) }} · {{ when(a.createdAt) }}</small></span>
          <p v-if="a.text" class="text">{{ a.text }}</p>
          <span class="acts">
            <button type="button" :disabled="busy" @click="act('POST', `/tribe/applications/${a.playerId}/accept`)">{{ t('tribe.applications.accept') }}</button>
            <button type="button" class="secondary" :disabled="busy" @click="act('DELETE', `/tribe/applications/${a.playerId}`)">{{ t('tribe.applications.reject') }}</button>
          </span>
        </li>
      </ul>
    </div>
  </div>
</template>

<style scoped>
.recruitment { display: grid; gap: 1rem; }
@media (min-width: 800px) { .recruitment { grid-template-columns: 1fr 1fr; align-items: start; } }
.box { background: var(--panel); border: 1px solid var(--line); border-radius: 4px; padding-bottom: .5rem; }
.head { margin: 0; padding: .3rem .5rem; font-size: 1rem; font-style: normal; }
.pad { padding: .5rem; margin: 0; }
.list { list-style: none; margin: 0; padding: 0; }
.list li { display: flex; flex-wrap: wrap; gap: .3rem .6rem; align-items: center; padding: .4rem .5rem; border-bottom: 1px solid var(--line); }
.list li button { padding: .15rem .5rem; margin-left: auto; }
.application { display: grid !important; }
.text { margin: 0; white-space: pre-wrap; font-style: italic; }
.acts { display: flex; gap: .3rem; }
.acts button { margin-left: 0 !important; }
.inline { display: flex; gap: .5rem; align-items: end; flex-wrap: wrap; }
.check { display: flex; gap: .4rem; align-items: center; font-weight: 400; }
</style>
