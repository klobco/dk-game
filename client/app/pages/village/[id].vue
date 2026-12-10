<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { BUILDING_ORDER } from '~/utils/village'

// The game shell: menus, village bar and resource bar stay; only the screen inside changes.
const route = useRoute()
const { t, locale } = useI18n()
const state = createVillageState(() => route.params.id as string)
provide(VILLAGE_STATE, state)
const { village, current, error, actionError, now, offset, serverNow } = state

onMounted(state.start)
onBeforeUnmount(state.stop)
watch(() => route.params.id, () => state.load())

const base = computed(() => `/village/${route.params.id}`)

const builtBuildings = computed(() => {
  const v = village.value
  if (!v) return []
  return BUILDING_ORDER
    .map(key => v.buildings.find(b => b.key === key))
    .filter(b => b && b.level > 0) as { key: string; level: number }[]
})

const incomingAttacks = computed(() =>
  (village.value?.movements ?? []).filter(m => m.direction === 'incoming' && m.kind === 'attack'))

const firstAttackIn = computed(() => {
  const first = incomingAttacks.value[0]
  return first ? secondsUntil(first.arrivesAt, now.value, offset.value) : 0
})

const serverClock = computed(() => new Date(serverNow.value).toLocaleTimeString(locale.value))

function protectionEnd(iso: string) {
  return new Date(Date.parse(iso) - offset.value).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}
</script>

<template>
  <FormErrors :error="error" />
  <div v-if="village && current" class="game">
    <nav class="game-menu">
      <NuxtLink :to="base" exact-active-class="active">
        <GameIcon name="village.default" :size="20" /> {{ t('game.overview') }}
      </NuxtLink>
      <NuxtLink :to="`${base}/map`" active-class="active">🗺 {{ t('village.map') }}</NuxtLink>
      <NuxtLink :to="`${base}/troops`" active-class="active">⚔ {{ t('village.troops') }}</NuxtLink>
      <NuxtLink :to="`${base}/reports`" active-class="active">
        📜 {{ t('reports.title') }}<span v-if="village.unreadReports" class="unread">{{ village.unreadReports }}</span>
      </NuxtLink>
      <NuxtLink :to="`${base}/messages`" active-class="active">
        ✉ {{ t('messages.title') }}<span v-if="village.unreadMessages" class="unread">{{ village.unreadMessages }}</span>
      </NuxtLink>
      <NuxtLink :to="`${base}/ranking`" active-class="active">🏆 {{ t('ranking.title') }}</NuxtLink>
    </nav>

    <nav class="building-menu">
      <NuxtLink v-for="b in builtBuildings" :key="b.key" :to="`${base}/building/${b.key}`" active-class="active">
        <GameIcon :name="`building.${b.key}`" :size="20" /> {{ t(`buildings.${b.key}.name`) }}
      </NuxtLink>
    </nav>

    <div class="village-bar">
      <NuxtLink :to="base" class="village-name">
        <strong>{{ village.name }}</strong> {{ t('village.coords', { x: village.x, y: village.y }) }}
        <small class="muted">{{ t('map.points', { points: village.points }) }}</small>
        <small v-if="village.allegiance < 100" class="allegiance" :title="t('village.allegiance')">⚑ {{ village.allegiance }}</small>
      </NuxtLink>
      <div class="resource-strip">
        <span v-for="key in RESOURCE_KEYS" :key="key" class="res" :class="{ full: current[key] >= village.storageCapacity }"
              :title="t('village.perHour', { amount: Math.round(village.productionPerHour[key]) })">
          <GameIcon :name="`resource.${key}`" :size="18" :label="t(`resources.${key}`)" /> {{ Math.floor(current[key]) }}
        </span>
        <span class="res" :title="t('village.capacity', { amount: village.storageCapacity })">
          <GameIcon name="building.storehouse" :size="18" /> {{ village.storageCapacity }}
        </span>
        <span class="res" :title="t('village.population')">
          <GameIcon name="resource.population" :size="18" :label="t('village.population')" /> {{ village.population.used }}/{{ village.population.cap }}
        </span>
      </div>
    </div>

    <p v-if="incomingAttacks.length" class="notice danger">
      ⚔ {{ t('game.incomingAttacks', { n: incomingAttacks.length, time: formatDuration(firstAttackIn) }) }}
      <NuxtLink :to="`${base}/troops`">{{ t('game.show') }}</NuxtLink>
    </p>
    <p v-if="village.protectedUntil" class="notice">🛡 {{ t('village.protectedUntil', { date: protectionEnd(village.protectedUntil) }) }}</p>

    <FormErrors :error="actionError" />

    <section class="card screen">
      <NuxtPage :page-key="(r: any) => r.fullPath" />
    </section>
    <p class="server-time muted">{{ t('game.serverTime', { time: serverClock }) }}</p>
  </div>
</template>

<style scoped>
.game { display: grid; gap: .5rem; }
.game-menu, .building-menu {
  display: flex; gap: .25rem; overflow-x: auto; scrollbar-width: thin; white-space: nowrap;
  background: var(--accent); border-radius: 8px; padding: .3rem;
}
.building-menu { background: var(--panel); border: 1px solid var(--line); }
.game-menu a, .building-menu a {
  display: inline-flex; align-items: center; gap: .3rem; padding: .35rem .6rem; border-radius: 6px;
  text-decoration: none; font-weight: 600; flex: none;
}
.game-menu a { color: var(--accent-ink); }
.game-menu a.active { background: rgba(255, 255, 255, .2); }
.building-menu a { color: var(--ink); font-size: .92rem; }
.building-menu a.active { background: var(--line); }
.unread { margin-left: .25rem; min-width: 1.2rem; padding: 0 .3rem; border-radius: 1rem; background: #fff; color: var(--danger); font-size: .78rem; text-align: center; }
.village-bar {
  display: flex; flex-wrap: wrap; gap: .4rem .8rem; justify-content: space-between; align-items: center;
  background: var(--panel); border: 1px solid var(--line); border-radius: 8px; padding: .4rem .6rem;
}
.village-name { color: var(--ink); text-decoration: none; display: flex; gap: .4rem; align-items: baseline; flex-wrap: wrap; }
.resource-strip { display: flex; flex-wrap: wrap; gap: .3rem .8rem; }
.res { display: inline-flex; align-items: center; gap: .25rem; font-weight: 600; font-variant-numeric: tabular-nums; }
.res.full { color: var(--danger); }
.notice { margin: 0; background: var(--panel); border: 1px solid var(--line); border-radius: 8px; padding: .45rem .7rem; }
.notice.danger { border-color: var(--danger); color: var(--danger); font-weight: 600; }
.screen { min-height: 12rem; }
.server-time { text-align: right; font-size: .8rem; margin: 0; }
.allegiance { color: var(--danger); font-weight: 600; margin-left: .3rem; }
</style>
