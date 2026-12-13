<script setup lang="ts">
import { TRIBE_ROLES, type ForumInfo, type ForumList, type TribeRole } from '~/utils/tribe'

// The tribe's forums the player may read, the newest threads, and for leaders: add, rename, remove forums.
const route = useRoute()
const { t, locale } = useI18n()
const confirm = useConfirm()
const { worldId } = useTribe()
const forumName = useForumName()
const list = ref<ForumList | null>(null)
const error = ref<unknown>(null)
const busy = ref(false)
const adding = reactive({ name: '', minRole: 'RECRUIT' as TribeRole })
const editing = ref<{ id: number; name: string; minRole: TribeRole } | null>(null)
const base = computed(() => `/village/${route.params.id}/tribe/forum`)
const when = (iso: string | null) => (iso ? new Date(iso).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' }) : '')

async function send(method: 'GET' | 'POST' | 'PUT' | 'DELETE', path = '', body?: unknown) {
  busy.value = true
  try {
    list.value = await api<ForumList>(`/api/worlds/${worldId.value}/tribe/forums${path}`, { method, body })
    error.value = null
    return true
  } catch (e) {
    error.value = e
    return false
  } finally {
    busy.value = false
  }
}

async function add() {
  if (await send('POST', '', { ...adding })) adding.name = ''
}

function edit(f: ForumInfo) {
  editing.value = { id: f.id, name: forumName(f), minRole: f.minRole }
}

async function save() {
  const e = editing.value
  if (e && await send('PUT', `/${e.id}`, { name: e.name, minRole: e.minRole })) editing.value = null
}

async function remove(f: ForumInfo) {
  if ((await confirm({ text: t('tribe.forum.deleteConfirm', { name: forumName(f) }), danger: true }))) await send('DELETE', `/${f.id}`)
}

onMounted(() => send('GET'))
</script>

<template>
  <div class="forums">
    <FormErrors :error="error" />
    <template v-if="list">
      <div v-if="list.latest.length" class="box">
        <h2 class="bar-head head">{{ t('tribe.forum.latest') }}</h2>
        <div class="table-scroll">
          <table class="table">
            <tbody>
              <tr v-for="th in list.latest" :key="th.id" :class="{ 'is-unread': th.unread }">
                <td><NuxtLink :to="`${base}/thread/${th.id}?page=-1`" class="game-link">{{ th.title }}</NuxtLink></td>
                <td class="muted small">{{ forumName(list.forums.find(f => f.id === th.forumId) ?? { name: '', defaultKey: null }) }}</td>
                <td class="small">{{ th.lastAuthor }} · {{ when(th.lastPostAt) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="table-scroll">
        <table class="table">
          <thead>
            <tr><th>{{ t('tribe.forum.forum') }}</th><th>{{ t('tribe.forum.access') }}</th><th>{{ t('tribe.forum.threads') }}</th><th>{{ t('tribe.forum.lastPost') }}</th><th v-if="list.canManage" /></tr>
          </thead>
          <tbody>
            <tr v-for="f in list.forums" :key="f.id">
              <template v-if="editing?.id === f.id">
                <td><input v-model="editing.name" maxlength="40" :aria-label="t('tribe.forum.name')" /></td>
                <td>
                  <select v-model="editing.minRole" :aria-label="t('tribe.forum.access')">
                    <option v-for="r in TRIBE_ROLES" :key="r" :value="r">{{ t('tribe.forum.from', { role: t(`tribe.role.${r}`) }) }}</option>
                  </select>
                </td>
                <td colspan="2" />
                <td class="acts">
                  <button type="button" :disabled="busy" @click="save">{{ t('tribe.save') }}</button>
                  <button type="button" class="secondary" @click="editing = null">{{ t('tribe.cancel') }}</button>
                </td>
              </template>
              <template v-else>
                <td>
                  <NuxtLink :to="`${base}/${f.id}`" class="game-link forum-name">{{ forumName(f) }}</NuxtLink>
                  <span v-if="f.unread" class="unread" :title="t('tribe.forum.unread')">{{ f.unread }}</span>
                </td>
                <td class="small">{{ t('tribe.forum.from', { role: t(`tribe.role.${f.minRole}`) }) }}</td>
                <td>{{ f.threads }}</td>
                <td class="small">{{ f.lastAuthor ? `${f.lastAuthor} · ${when(f.lastPostAt)}` : '---' }}</td>
                <td v-if="list.canManage" class="acts">
                  <button type="button" class="secondary" @click="edit(f)">{{ t('tribe.edit') }}</button>
                  <button type="button" class="secondary" :disabled="busy" @click="remove(f)">{{ t('tribe.forum.delete') }}</button>
                </td>
              </template>
            </tr>
          </tbody>
        </table>
      </div>

      <form v-if="list.canManage" class="add" @submit.prevent="add">
        <label>{{ t('tribe.forum.name') }} <input v-model="adding.name" maxlength="40" required /></label>
        <label>{{ t('tribe.forum.access') }}
          <select v-model="adding.minRole">
            <option v-for="r in TRIBE_ROLES" :key="r" :value="r">{{ t('tribe.forum.from', { role: t(`tribe.role.${r}`) }) }}</option>
          </select>
        </label>
        <button type="submit" :disabled="busy">{{ t('tribe.forum.add') }}</button>
      </form>
    </template>
  </div>
</template>

<style scoped>
.forums { display: grid; gap: .8rem; }
.head { margin: 0; padding: .55rem .8rem; font-size: 1.02rem; font-style: normal; }
.table { width: 100%; border-collapse: separate; border-spacing: 0; background: var(--panel); }
.table th, .table td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); }
.forum-name { font-size: 1.05rem; }
.small { font-size: .85rem; }
tr.is-unread a { font-weight: 800; }
.acts { white-space: nowrap; text-align: right !important; }
.acts button { padding: .15rem .5rem; margin-left: .25rem; }
.add { display: flex; flex-wrap: wrap; gap: .6rem; align-items: end; }
td input, td select { padding: .25rem .35rem; }
</style>
