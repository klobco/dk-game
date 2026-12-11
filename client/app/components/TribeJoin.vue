<script setup lang="ts">
// For players without a tribe: their invites, their applications and a form to found one.
const route = useRoute()
const { t, locale } = useI18n()
const { home, busy, act } = useTribe()
const name = ref('')
const tag = ref('')
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
const tribeLink = (id: number) => `/village/${route.params.id}/tribes/${id}`
</script>

<template>
  <div v-if="home" class="join">
    <h1>{{ t('tribe.title') }}</h1>
    <p class="muted">{{ t('tribe.noTribe') }}</p>

    <div class="cols">
      <div class="box">
        <h2 class="bar-head head">{{ t('tribe.invites.mine') }}</h2>
        <p v-if="!home.myInvites.length" class="muted pad">{{ t('tribe.invites.none') }}</p>
        <ul v-else class="list">
          <li v-for="i in home.myInvites" :key="i.tribeId">
            <NuxtLink :to="tribeLink(i.tribeId)" class="game-link">{{ i.name }} [{{ i.tag }}]</NuxtLink>
            <small class="muted">{{ t('tribe.invites.from', { name: i.invitedBy ?? '---', date: when(i.createdAt) }) }}</small>
            <span class="acts">
              <button type="button" :disabled="busy" @click="act('POST', `/tribe-invites/${i.tribeId}/accept`)">{{ t('tribe.invites.accept') }}</button>
              <button type="button" class="secondary" :disabled="busy" @click="act('DELETE', `/tribe-invites/${i.tribeId}`)">{{ t('tribe.invites.decline') }}</button>
            </span>
          </li>
        </ul>

        <template v-if="home.myApplications.length">
          <h2 class="bar-head head">{{ t('tribe.applications.mine') }}</h2>
          <ul class="list">
            <li v-for="a in home.myApplications" :key="a.tribeId">
              <NuxtLink :to="tribeLink(a.tribeId)" class="game-link">{{ a.name }} [{{ a.tag }}]</NuxtLink>
              <small class="muted">{{ when(a.createdAt) }}</small>
            </li>
          </ul>
        </template>
        <p class="pad"><NuxtLink :to="{ path: `/village/${route.params.id}/ranking`, query: { tab: 'tribes' } }" class="game-link">{{ t('tribe.browse') }}</NuxtLink></p>
      </div>

      <form class="box found" @submit.prevent="act('POST', '/tribes', { name, tag })">
        <h2 class="bar-head head">{{ t('tribe.found.title') }}</h2>
        <label>{{ t('tribe.found.name') }} <input v-model="name" maxlength="40" required /></label>
        <label>{{ t('tribe.found.tag') }} <input v-model="tag" maxlength="6" required /></label>
        <small class="muted">{{ t('tribe.found.hint') }}</small>
        <button type="submit" :disabled="busy">{{ t('tribe.found.submit') }}</button>
      </form>
    </div>
  </div>
</template>

<style scoped>
.join h1 { margin-top: 0; }
.cols { display: grid; gap: 1rem; }
@media (min-width: 800px) { .cols { grid-template-columns: 1fr 1fr; align-items: start; } }
.box { background: var(--panel); border: 1px solid var(--line); border-radius: 4px; }
.head { margin: 0; padding: .3rem .5rem; font-size: 1rem; font-style: normal; }
.pad { margin: .5rem; }
.list { list-style: none; margin: 0; padding: 0; }
.list li { display: flex; flex-wrap: wrap; gap: .3rem .6rem; align-items: center; padding: .4rem .5rem; border-bottom: 1px solid var(--line); }
.acts { margin-left: auto; display: flex; gap: .3rem; }
.acts button { padding: .2rem .6rem; }
.found { padding-bottom: .6rem; }
.found label, .found small, .found button { margin: 0 .6rem; }
.found button { justify-self: start; }
</style>
