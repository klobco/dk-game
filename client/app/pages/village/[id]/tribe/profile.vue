<script setup lang="ts">
// Tribe properties: numbers everyone sees, name, tag and description for leaders, dissolving for the founder.
const route = useRoute()
const { t, locale } = useI18n()
const confirm = useConfirm()
const { home, worldId, busy, act, can } = useTribe()
const editing = ref(false)
const form = reactive({ name: '', tag: '', description: '' })
const founder = computed(() => home.value?.members.find(m => m.role === 'FOUNDER') ?? null)
const when = (iso: string) => new Date(iso).toLocaleDateString(locale.value)

function edit() {
  const tr = home.value?.tribe
  if (!tr) return
  Object.assign(form, { name: tr.name, tag: tr.tag, description: tr.description })
  editing.value = true
}

async function save() {
  if (await act('PUT', '/tribe/profile', { ...form })) editing.value = false
}

async function dissolve() {
  if (!(await confirm({ text: t('tribe.dissolveConfirm'), danger: true }))) return
  await act('DELETE', '/tribe')
}
</script>

<template>
  <div v-if="home?.tribe" class="profile">
    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.profile.title') }}</h2>
      <form v-if="editing" class="pad" @submit.prevent="save">
        <label>{{ t('tribe.found.name') }} <input v-model="form.name" maxlength="40" required /></label>
        <label>{{ t('tribe.found.tag') }} <input v-model="form.tag" maxlength="6" required /></label>
        <label>{{ t('tribe.profile.description') }}</label>
        <MessageComposer v-model="form.description" :world-id="worldId" :rows="8" />
        <span class="row">
          <button type="submit" :disabled="busy">{{ t('tribe.save') }}</button>
          <button type="button" class="secondary" @click="editing = false">{{ t('tribe.cancel') }}</button>
        </span>
      </form>
      <table v-else class="stats">
        <tbody>
          <tr><th>{{ t('tribe.found.name') }}</th><td>{{ home.tribe.name }}</td></tr>
          <tr><th>{{ t('tribe.found.tag') }}</th><td>{{ home.tribe.tag }}</td></tr>
          <tr><th>{{ t('tribe.profile.founder') }}</th><td><PlayerLink :name="founder?.name ?? null" :id="founder?.playerId" /></td></tr>
          <tr><th>{{ t('tribe.profile.members') }}</th><td>{{ home.tribe.memberCount }} / {{ home.tribe.maxMembers }}</td></tr>
          <tr><th>{{ t('tribe.profile.points') }}</th><td>{{ home.tribe.points.toLocaleString() }}</td></tr>
          <tr><th>{{ t('tribe.profile.average') }}</th><td>{{ Math.round(home.tribe.points / Math.max(1, home.tribe.memberCount)).toLocaleString() }}</td></tr>
          <tr><th>{{ t('tribe.profile.rank') }}</th><td>{{ home.tribe.rank }}.</td></tr>
          <tr><th>{{ t('tribe.profile.founded') }}</th><td>{{ when(home.tribe.createdAt) }}</td></tr>
        </tbody>
      </table>
      <span v-if="!editing" class="row pad">
        <button v-if="can('manage')" type="button" class="secondary" @click="edit">{{ t('tribe.edit') }}</button>
        <NuxtLink :to="`/village/${route.params.id}/tribes/${home.tribe.id}`" class="game-link">{{ t('tribe.profile.public') }}</NuxtLink>
      </span>

      <template v-if="can('dissolve')">
        <h2 class="bar-head head">{{ t('tribe.dissolve') }}</h2>
        <p class="pad muted">{{ t('tribe.dissolveHint') }}</p>
        <button type="button" class="danger-btn" :disabled="busy" @click="dissolve">{{ t('tribe.dissolve') }}</button>
      </template>
    </div>

    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.profile.description') }}</h2>
      <div class="pad">
        <RichText v-if="home.tribe.description" :body="home.tribe.description" :world-id="worldId" />
        <p v-else class="muted">{{ t('tribe.profile.noDescription') }}</p>
      </div>
    </div>
  </div>
</template>

<style scoped>
.profile { display: grid; gap: 1rem; }
@media (min-width: 800px) { .profile { grid-template-columns: 1fr 1fr; align-items: start; } }
.box { padding-bottom: .5rem; }
.head { margin: 0; padding: .55rem .8rem; font-size: 1.02rem; font-style: normal; }
.pad { padding: .7rem .8rem; }
.stats { width: 100%; border-collapse: separate; border-spacing: 0; }
.stats th, .stats td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); }
.stats th { width: 45%; font-weight: 600; background: none; }
.row { display: flex; gap: .6rem; align-items: center; }
.danger-btn { margin: 0 .5rem; }
</style>
