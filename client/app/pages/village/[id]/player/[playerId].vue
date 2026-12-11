<script setup lang="ts">
import { distance } from '~/utils/map'

interface ProfileVillage { id: number; name: string; x: number; y: number; points: number }
interface Profile {
  playerId: number
  name: string
  rank: number
  points: number
  villageCount: number
  own: boolean
  protectedPlayer: boolean
  tribe: { id: number; tag: string; name: string } | null
  villages: ProfileVillage[]
}

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const { village: home } = useVillageState()
const worldId = computed(() => home.value?.worldId ?? 1)
const fromVillage = computed(() => home.value?.id ?? null)

const profile = ref<Profile | null>(null)
const error = ref<unknown>(null)
const tribe = useTribe()
const invited = ref(false)
// Players who may invite see a button for players who are not in their tribe yet.
const canInvite = computed(() => {
  const p = profile.value
  return !!p && !p.own && tribe.can('invite') && p.tribe?.id !== tribe.home.value?.tribe?.id
})

onMounted(async () => {
  tribe.load()
  try {
    profile.value = await api<Profile>(`/api/worlds/${worldId.value}/players/${route.params.playerId}`)
  } catch (e) {
    error.value = e
  }
})

async function invite() {
  if (profile.value && await tribe.act('POST', '/tribe/invites', { name: profile.value.name })) invited.value = true
}

// The minimap looks at the middle of the player's villages.
const centre = computed(() => {
  const vs = profile.value?.villages ?? []
  if (!vs.length) return { x: home.value?.x ?? 250, y: home.value?.y ?? 250 }
  return {
    x: Math.round(vs.reduce((s, v) => s + v.x, 0) / vs.length),
    y: Math.round(vs.reduce((s, v) => s + v.y, 0) / vs.length),
  }
})
const highlight = computed(() => (profile.value?.villages ?? []).map(v => ({ x: v.x, y: v.y })))
const from = computed(() => (home.value ? { x: home.value.x, y: home.value.y } : null))

function showOnMap(x: number, y: number) {
  router.push({ path: `/village/${route.params.id}/map`, query: { x, y } })
}

function far(v: ProfileVillage) {
  return from.value ? distance(from.value.x, from.value.y, v.x, v.y).toFixed(1) : ''
}
</script>

<template>
  <section class="profile">
    <FormErrors :error="error" />
    <template v-if="profile">
      <h1>{{ profile.name }} <small v-if="profile.own" class="muted">{{ t('profile.you') }}</small></h1>

      <div class="profile-grid">
        <div class="panel">
          <h2 class="bar">
            <GameIcon name="action.player" :size="18" class="dark-icon" /> {{ profile.name }}
          </h2>
          <MiniMap
            :world-id="worldId"
            :map-size="500"
            :centre="centre"
            :current="from"
            :highlight="highlight"
            @move="showOnMap"
          />
          <table class="table stats">
            <tbody>
              <tr><th>{{ t('profile.points') }}</th><td>{{ profile.points.toLocaleString() }}</td></tr>
              <tr><th>{{ t('profile.rank') }}</th><td>{{ profile.rank }}.</td></tr>
              <tr><th>{{ t('profile.villages') }}</th><td>{{ profile.villageCount }}</td></tr>
              <tr><th>{{ t('profile.tribe') }}</th><td><TribeLink v-if="profile.tribe" :tag="profile.tribe.tag" :id="profile.tribe.id" :title="profile.tribe.name" /><span v-else class="muted">{{ t('profile.noTribe') }}</span></td></tr>
              <tr v-if="profile.protectedPlayer"><th>🛡</th><td>{{ t('map.protected') }}</td></tr>
            </tbody>
          </table>
          <NuxtLink v-if="!profile.own" :to="{ path: `/village/${route.params.id}/messages/new`, query: { to: profile.name } }" class="button write">
            ✉ {{ t('messages.writeTo') }}
          </NuxtLink>
          <FormErrors :error="tribe.error.value" />
          <p v-if="invited" class="muted">{{ t('tribe.invites.sent') }}</p>
          <button v-else-if="canInvite" type="button" class="secondary invite" :disabled="tribe.busy.value" @click="invite">🛡 {{ t('tribe.invites.invitePlayer') }}</button>
        </div>

        <div class="panel">
          <h2 class="bar">{{ t('profile.villageList', { n: profile.villages.length }) }}</h2>
          <table class="table">
            <thead>
              <tr><th>{{ t('profile.village') }}</th><th>{{ t('profile.coords') }}</th><th>{{ t('profile.points') }}</th><th /></tr>
            </thead>
            <tbody>
              <tr v-for="v in profile.villages" :key="v.id">
                <td>
                  <NuxtLink v-if="profile.own" :to="`/village/${v.id}`">{{ v.name }}</NuxtLink>
                  <span v-else>{{ v.name }}</span>
                </td>
                <td>
                  <a href="#" @click.prevent="showOnMap(v.x, v.y)">{{ t('village.coords', { x: v.x, y: v.y }) }}</a>
                  <small v-if="from && v.id !== fromVillage" class="muted"> · {{ far(v) }}</small>
                </td>
                <td>{{ v.points }}</td>
                <td class="acts">
                  <template v-if="fromVillage && v.id !== fromVillage">
                    <NuxtLink v-if="!profile.own && !profile.protectedPlayer" :to="{ path: `/village/${fromVillage}/send`, query: { x: v.x, y: v.y, kind: 'attack' } }" :title="t('map.action.attack')" class="act attack">
                      <GameIcon name="action.attack" :size="16" />
                    </NuxtLink>
                    <NuxtLink :to="{ path: `/village/${fromVillage}/send`, query: { x: v.x, y: v.y, kind: 'support' } }" :title="t('map.action.support')" class="act">
                      <GameIcon name="action.support" :size="16" />
                    </NuxtLink>
                  </template>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.profile h1 { margin-top: 0; }
.profile-grid { display: grid; gap: 1rem; }
@media (min-width: 800px) {
  .profile-grid { grid-template-columns: 320px minmax(0, 1fr); align-items: start; }
}
.panel { display: grid; gap: .5rem; }
.bar { display: flex; align-items: center; gap: .4rem; margin: 0; padding: .3rem .5rem; background: linear-gradient(#e3cb98, #d4b57a); border-bottom: 2px solid var(--line); font-size: 1rem; }
.write, .invite { justify-self: start; }
.dark-icon { filter: brightness(.3); }
.table { width: 100%; border-collapse: collapse; }
.table th, .table td { text-align: left; padding: .35rem .4rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.stats th { width: 45%; font-weight: 600; }
.acts { white-space: nowrap; text-align: right; }
.act { display: inline-flex; align-items: center; justify-content: center; width: 28px; height: 28px; border-radius: 6px; background: #3a2a19; margin-left: .25rem; }
.act.attack { background: #6a2416; }
</style>
