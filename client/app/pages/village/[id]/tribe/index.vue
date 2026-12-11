<script setup lang="ts">
import type { TribeEvent } from '~/utils/tribe'

// Tribe overview: what happened lately, and the announcement for members.
const { t, locale } = useI18n()
const { home, worldId, busy, act, can } = useTribe()
const older = ref<TribeEvent[]>([])
const more = ref<boolean | null>(null)
const editing = ref(false)
const text = ref('')
const loadError = ref<unknown>(null)

const events = computed(() => [...(home.value?.events ?? []), ...older.value])
const hasMore = computed(() => more.value ?? home.value?.moreEvents ?? false)
const when = (iso: string) => new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })

async function loadOlder() {
  const last = events.value[events.value.length - 1]
  if (!last) return
  try {
    const page = await api<{ events: TribeEvent[]; more: boolean }>(`/api/worlds/${worldId.value}/tribe/events?before=${last.id}`)
    older.value = [...older.value, ...page.events]
    more.value = page.more
  } catch (e) {
    loadError.value = e
  }
}

function edit() {
  text.value = home.value?.tribe?.announcement ?? ''
  editing.value = true
}

async function save() {
  if (await act('PUT', '/tribe/announcement', { text: text.value })) editing.value = false
}

async function leave() {
  if (!window.confirm(t('tribe.leaveConfirm'))) return
  await act('POST', '/tribe/leave')
}
</script>

<template>
  <div v-if="home?.tribe" class="overview">
    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.events.title') }}</h2>
      <FormErrors :error="loadError" />
      <table class="events">
        <tbody>
          <tr v-for="e in events" :key="e.id">
            <td class="when">{{ when(e.happenedAt) }}</td>
            <td><TribeEventText :event="e" /></td>
          </tr>
        </tbody>
      </table>
      <button v-if="hasMore" type="button" class="secondary more" @click="loadOlder">{{ t('tribe.events.older') }}</button>
      <button type="button" class="secondary leave" :disabled="busy" @click="leave">{{ t('tribe.leave') }}</button>
    </div>

    <div class="box">
      <h2 class="bar-head head">{{ t('tribe.announcement.title') }}</h2>
      <form v-if="editing" class="pad" @submit.prevent="save">
        <MessageComposer v-model="text" :world-id="worldId" :rows="8" />
        <span class="row">
          <button type="submit" :disabled="busy">{{ t('tribe.save') }}</button>
          <button type="button" class="secondary" @click="editing = false">{{ t('tribe.cancel') }}</button>
        </span>
      </form>
      <template v-else>
        <div class="pad">
          <RichText v-if="home.tribe.announcement" :body="home.tribe.announcement" :world-id="worldId" />
          <p v-else class="muted">{{ t('tribe.announcement.empty') }}</p>
        </div>
        <button v-if="can('manage')" type="button" class="secondary edit" @click="edit">{{ t('tribe.edit') }}</button>
      </template>
    </div>
  </div>
</template>

<style scoped>
.overview { display: grid; gap: 1rem; }
@media (min-width: 800px) { .overview { grid-template-columns: 3fr 2fr; align-items: start; } }
.box { background: var(--panel); border: 1px solid var(--line); border-radius: 4px; padding-bottom: .5rem; }
.head { margin: 0; padding: .3rem .5rem; font-size: 1rem; font-style: normal; }
.pad { padding: .5rem; }
.events { width: 100%; border-collapse: collapse; }
.events td { padding: .3rem .5rem; border-bottom: 1px solid var(--line); vertical-align: top; }
.when { white-space: nowrap; font-size: .85rem; color: var(--muted); width: 1%; }
.more, .leave, .edit { margin: .5rem .5rem 0; }
.row { display: flex; gap: .4rem; }
</style>
