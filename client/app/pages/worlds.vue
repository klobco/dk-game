<script setup lang="ts">
interface WorldSummary {
  id: number
  name: string
  speed: number
  mapSize: number
  openForJoin: boolean
  playerId: number | null
}
interface PlayerView {
  playerId: number
  villages: { id: number }[]
}

const { t } = useI18n()
const worlds = ref<WorldSummary[]>([])
const names = reactive<Record<number, string>>({})
const errors = reactive<Record<number, unknown>>({})
const loadError = ref<unknown>(null)

onMounted(async () => {
  try {
    worlds.value = await api<WorldSummary[]>('/api/worlds')
  } catch (e) {
    loadError.value = e
  }
})

async function openWorld(view: PlayerView) {
  const first = view.villages[0]
  if (first) await navigateTo(`/village/${first.id}`)
}

async function play(world: WorldSummary) {
  try {
    await openWorld(await api<PlayerView>(`/api/worlds/${world.id}/me`))
  } catch (e) {
    errors[world.id] = e
  }
}

async function join(world: WorldSummary) {
  errors[world.id] = null
  try {
    await openWorld(await api<PlayerView>(`/api/worlds/${world.id}/join`, { method: 'POST', body: { playerName: names[world.id] ?? '' } }))
  } catch (e) {
    errors[world.id] = e
  }
}
</script>

<template>
  <section>
    <h1>{{ t('worlds.title') }}</h1>
    <FormErrors :error="loadError" />
    <div class="grid">
      <article v-for="world in worlds" :key="world.id" class="card world">
        <SceneBanner :buildings="['sawmill', 'keep', 'granary']" />
        <h2>{{ world.name }}</h2>
        <p class="muted">{{ t('worlds.speed', { speed: world.speed }) }} · {{ t('worlds.mapSize', { size: world.mapSize }) }}</p>
        <button v-if="world.playerId" type="button" @click="play(world)">{{ t('worlds.play') }}</button>
        <form v-else-if="world.openForJoin" @submit.prevent="join(world)">
          <label>
            {{ t('worlds.playerName') }}
            <input v-model="names[world.id]" maxlength="24" required />
            <small class="muted">{{ t('worlds.playerNameHint') }}</small>
          </label>
          <button type="submit">{{ t('worlds.join') }}</button>
        </form>
        <p v-else class="muted">{{ t('worlds.closed') }}</p>
        <FormErrors :error="errors[world.id]" />
      </article>
    </div>
  </section>
</template>
