<script setup lang="ts">
import { RELATION_KINDS, type Diplomacy, type RelationKind, type TribeRelation } from '~/utils/tribe'
import { MAP_COLOURS } from '~/utils/map'

// Allies and pacts need the other tribe to accept; enemies are marked by this tribe alone and the other tribe
// never sees it. Members see everything here, diplomats and up change it.
const route = useRoute()
const { t, locale } = useI18n()
const confirm = useConfirm()
const { worldId } = useTribe()
const view = ref<Diplomacy | null>(null)
const error = ref<unknown>(null)
const busy = ref(false)
const tag = ref('')
const kind = ref<RelationKind>('ALLY')
const when = (iso: string) => new Date(iso).toLocaleDateString(locale.value)
const tribeLink = (id: number) => `/village/${route.params.id}/tribes/${id}`
const COLOUR: Record<RelationKind, string> = { ALLY: MAP_COLOURS.ally, NAP: MAP_COLOURS.nap, ENEMY: MAP_COLOURS.enemy }

async function send(method: 'GET' | 'POST' | 'DELETE', path = '', body?: unknown) {
  busy.value = true
  try {
    view.value = await api<Diplomacy>(`/api/worlds/${worldId.value}/tribe/diplomacy${path}`, { method, body })
    error.value = null
    return true
  } catch (e) {
    error.value = e
    return false
  } finally {
    busy.value = false
  }
}

const byKind = (k: RelationKind) => (view.value?.relations ?? []).filter(r => r.kind === k)

async function add() {
  if (await send('POST', '', { tag: tag.value, kind: kind.value })) tag.value = ''
}

async function end(r: TribeRelation) {
  const key = r.kind === 'ENEMY' ? 'tribe.diplomacy.clearConfirm' : 'tribe.diplomacy.endConfirm'
  if ((await confirm({ text: t(key, { tag: r.tribe.tag }), danger: true }))) await send('DELETE', `/relations/${r.tribe.id}`)
}

onMounted(() => send('GET'))
</script>

<template>
  <div class="diplomacy">
    <p class="muted intro">{{ t('tribe.diplomacy.intro') }}</p>
    <FormErrors :error="error" />
    <template v-if="view">
      <div v-if="view.incoming.length" class="box offers">
        <h2 class="bar-head head">{{ t('tribe.diplomacy.incoming') }}</h2>
        <ul class="list">
          <li v-for="q in view.incoming" :key="q.tribe.id">
            <span>{{ t(`tribe.diplomacy.wants.${q.kind}`, { tag: q.tribe.tag }) }}</span>
            <NuxtLink :to="tribeLink(q.tribe.id)" class="game-link">{{ q.tribe.name }}</NuxtLink>
            <small class="muted">{{ t('tribe.diplomacy.offeredBy', { name: q.requestedBy, date: when(q.createdAt) }) }}</small>
            <span v-if="view.canEdit" class="acts">
              <button type="button" :disabled="busy" @click="send('POST', `/requests/${q.tribe.id}/accept`)">{{ t('tribe.diplomacy.accept') }}</button>
              <button type="button" class="secondary" :disabled="busy" @click="send('DELETE', `/requests/${q.tribe.id}`)">{{ t('tribe.diplomacy.decline') }}</button>
            </span>
          </li>
        </ul>
      </div>

      <div v-for="k in RELATION_KINDS" :key="k" class="box">
        <h2 class="bar-head head"><span class="swatch" :style="{ background: COLOUR[k] }" /> {{ t(`tribe.diplomacy.group.${k}`) }}</h2>
        <p v-if="!byKind(k).length" class="muted pad">{{ t('tribe.diplomacy.none') }}</p>
        <ul v-else class="list">
          <li v-for="r in byKind(k)" :key="r.tribe.id">
            <NuxtLink :to="tribeLink(r.tribe.id)" class="game-link">{{ r.tribe.tag }}</NuxtLink>
            <span>{{ r.tribe.name }}</span>
            <small class="muted">{{ t('tribe.diplomacy.since', { date: when(r.since) }) }}</small>
            <button v-if="view.canEdit" type="button" class="secondary" :disabled="busy" @click="end(r)">{{ t('tribe.diplomacy.end') }}</button>
          </li>
        </ul>
      </div>

      <div v-if="view.outgoing.length" class="box">
        <h2 class="bar-head head">{{ t('tribe.diplomacy.outgoing') }}</h2>
        <ul class="list">
          <li v-for="q in view.outgoing" :key="q.tribe.id">
            <NuxtLink :to="tribeLink(q.tribe.id)" class="game-link">{{ q.tribe.tag }}</NuxtLink>
            <span>{{ t(`tribe.relation.${q.kind}`) }}</span>
            <small class="muted">{{ t('tribe.diplomacy.offeredBy', { name: q.requestedBy, date: when(q.createdAt) }) }}</small>
            <button v-if="view.canEdit" type="button" class="secondary" :disabled="busy" @click="send('DELETE', `/offers/${q.tribe.id}`)">{{ t('tribe.diplomacy.cancel') }}</button>
          </li>
        </ul>
      </div>

      <form v-if="view.canEdit" class="add" @submit.prevent="add">
        <h2 class="head-plain">{{ t('tribe.diplomacy.add') }}</h2>
        <label>{{ t('tribe.diplomacy.tag') }} <NameSuggest v-model="tag" kind="tribe" :min-chars="2" :maxlength="6" required /></label>
        <label>{{ t('tribe.diplomacy.kind') }}
          <select v-model="kind">
            <option v-for="k in RELATION_KINDS" :key="k" :value="k">{{ t(`tribe.relation.${k}`) }}</option>
          </select>
        </label>
        <button type="submit" :disabled="busy">{{ kind === 'ENEMY' ? t('tribe.diplomacy.mark') : t('tribe.diplomacy.offer') }}</button>
        <small class="muted hint">{{ kind === 'ENEMY' ? t('tribe.diplomacy.enemyHint') : t('tribe.diplomacy.offerHint') }}</small>
      </form>
    </template>
  </div>
</template>

<style scoped>
.diplomacy { display: grid; gap: .8rem; }
.intro { margin: 0; }
.offers { border-color: var(--accent); }
.head { margin: 0; padding: .55rem .8rem; font-size: 1.02rem; font-style: normal; display: flex; align-items: center; gap: .4rem; }
.head-plain { margin: 0; width: 100%; font-size: 1.1rem; }
.pad { padding: .4rem .5rem; margin: 0; }
.list { list-style: none; margin: 0; padding: 0; }
.list li { display: flex; flex-wrap: wrap; gap: .3rem .7rem; align-items: center; padding: .4rem .5rem; border-bottom: 1px solid var(--line); }
.list li > button, .acts { margin-left: auto; }
.list button { padding: .15rem .55rem; }
.acts { display: flex; gap: .3rem; }
.swatch { display: inline-block; width: .85rem; height: .85rem; border-radius: 50%; border: 1px solid rgba(0, 0, 0, .6); }
.add { display: flex; flex-wrap: wrap; gap: .6rem; align-items: end; }
.hint { width: 100%; }
</style>
