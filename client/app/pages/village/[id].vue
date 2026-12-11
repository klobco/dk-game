<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { BUILDING_ORDER } from '~/utils/village'

// The game shell: menus, village bar and resource bar stay; only the screen inside changes.
definePageMeta({ layout: 'game' })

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
    <nav class="top-bar" :aria-label="t('game.menu')">
      <div class="top-buttons">
        <NuxtLink :to="base" exact-active-class="active" class="top-btn">
          <GameIcon name="village.default" :size="22" /> <span>{{ t('game.overview') }}</span>
        </NuxtLink>
        <NuxtLink :to="`${base}/map`" active-class="active" class="top-btn"><span class="glyph">🗺</span> <span>{{ t('village.map') }}</span></NuxtLink>
        <NuxtLink :to="`${base}/troops`" active-class="active" class="top-btn"><span class="glyph">⚔</span> <span>{{ t('village.troops') }}</span></NuxtLink>
        <NuxtLink :to="`${base}/reports`" active-class="active" class="top-btn">
          <span class="glyph">📜</span> <span>{{ t('reports.title') }}</span><span v-if="village.unreadReports" class="count">{{ village.unreadReports }}</span>
        </NuxtLink>
        <NuxtLink :to="`${base}/messages`" active-class="active" class="top-btn">
          <span class="glyph">✉</span> <span>{{ t('messages.title') }}</span><span v-if="village.unreadMessages" class="count">{{ village.unreadMessages }}</span>
        </NuxtLink>
        <NuxtLink :to="`${base}/tribe`" active-class="active" class="top-btn">
          <span class="glyph">🛡</span> <span>{{ t('tribe.title') }}</span><span v-if="village.tribeNotices" class="count">{{ village.tribeNotices }}</span>
        </NuxtLink>
        <NuxtLink :to="`${base}/ranking`" active-class="active" class="top-btn"><span class="glyph">🏆</span> <span>{{ t('ranking.title') }}</span></NuxtLink>
        <NuxtLink v-if="village.playerId" :to="`${base}/player/${village.playerId}`" active-class="active" class="top-btn">
          <GameIcon name="action.player" :size="20" /> <span>{{ t('game.profile') }}</span>
        </NuxtLink>
      </div>
    </nav>

    <div class="game-frame">
      <nav class="building-menu">
        <NuxtLink v-for="b in builtBuildings" :key="b.key" :to="`${base}/building/${b.key}`" active-class="active">
          <GameIcon :name="`building.${b.key}`" :size="24" /> {{ t(`buildings.${b.key}.name`) }}
        </NuxtLink>
      </nav>

      <div class="village-bar">
        <NuxtLink :to="base" class="village-name">
          <strong>{{ village.name }}</strong> <span class="coords">{{ t('village.coords', { x: village.x, y: village.y }) }}</span>
          <small class="muted">{{ t('map.points', { points: village.points }) }}</small>
          <small v-if="village.allegiance < 100" class="allegiance" :title="t('village.allegiance')">⚑ {{ village.allegiance }}</small>
        </NuxtLink>
        <div class="resource-strip">
          <span v-for="key in RESOURCE_KEYS" :key="key" class="res" :class="{ full: current[key] >= village.storageCapacity }"
                :title="`${t(`resources.${key}`)} · ${t('village.perHour', { amount: Math.round(village.productionPerHour[key]) })}`">
            <GameIcon :name="`resource.${key}`" :size="26" :label="t(`resources.${key}`)" /> {{ Math.floor(current[key]) }}
          </span>
          <span class="res" :title="t('village.capacity', { amount: village.storageCapacity })">
            <GameIcon name="building.storehouse" :size="26" /> {{ village.storageCapacity }}
          </span>
          <span class="res" :title="t('village.population')">
            <GameIcon name="resource.population" :size="26" :label="t('village.population')" /> {{ village.population.used }}/{{ village.population.cap }}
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
      <p class="server-time">{{ t('game.serverTime', { time: serverClock }) }}</p>
    </div>
  </div>
</template>

<style scoped>
.game { display: grid; gap: .6rem; align-content: start; }
.top-bar {
  background: linear-gradient(#7c1f10, #4e1208 70%, #3a0d05);
  border-top: 2px solid #b0782e; border-bottom: 3px solid #1c0a03;
  box-shadow: 0 3px 8px rgba(0, 0, 0, .55);
  overflow-x: auto; scrollbar-width: none;
}
.top-bar::-webkit-scrollbar { display: none; }
.top-buttons { display: flex; gap: .35rem; justify-content: center; padding: .45rem .6rem; width: max-content; min-width: 100%; }
.top-btn {
  display: inline-flex; align-items: center; gap: .35rem; padding: .38rem .75rem; flex: none;
  color: #f7e6be; text-decoration: none; font-weight: 700; font-size: .92rem; letter-spacing: .01em;
  background: linear-gradient(#5b2914, #2c1208); border: 1px solid #c3913f; border-radius: 5px;
  box-shadow: inset 0 1px 0 rgba(255, 230, 180, .25), 0 2px 3px rgba(0, 0, 0, .6);
  text-shadow: 0 1px 1px #000;
}
.top-btn:hover { background: linear-gradient(#743619, #3a180a); }
.top-btn.active { background: linear-gradient(#9a5a22, #5a2a10); border-color: #f0c873; color: #fff4d6; }
.glyph { font-size: 1.05rem; line-height: 1; }
.count { min-width: 1.35rem; padding: 0 .35rem; border-radius: 1rem; background: #f0c873; color: #4e1208; font-size: .8rem; text-align: center; text-shadow: none; }
.game-frame { width: 100%; max-width: 1200px; margin: 0 auto; padding: 0 .6rem 1rem; display: grid; gap: .55rem; align-content: start; }
.building-menu {
  display: flex; gap: .15rem; overflow-x: auto; scrollbar-width: thin; white-space: nowrap;
  background: linear-gradient(#ead6ab, #d9bf8b); border: 1px solid var(--frame); border-radius: 6px; padding: .25rem;
  box-shadow: 0 2px 4px rgba(0, 0, 0, .35);
}
.building-menu a {
  display: inline-flex; align-items: center; gap: .35rem; padding: .3rem .6rem; border-radius: 4px;
  text-decoration: none; font-weight: 700; flex: none; color: #3b2210; font-size: .92rem;
}
.building-menu a:hover { background: rgba(90, 40, 10, .12); }
.building-menu a.active { background: #7c1f10; color: #fff2d2; }
.village-bar {
  display: flex; flex-wrap: wrap; gap: .4rem .8rem; justify-content: space-between; align-items: center;
  background: linear-gradient(#f3e4c1, #e6cf9e); border: 1px solid var(--frame); border-radius: 6px; padding: .35rem .6rem;
  box-shadow: 0 2px 4px rgba(0, 0, 0, .35);
}
.village-name { color: var(--ink); text-decoration: none; display: flex; gap: .4rem; align-items: baseline; flex-wrap: wrap; font-size: 1.05rem; }
.coords { font-weight: 700; }
.resource-strip { display: flex; flex-wrap: wrap; gap: .3rem; }
.res {
  display: inline-flex; align-items: center; gap: .3rem; font-weight: 800; font-variant-numeric: tabular-nums; font-size: 1rem;
  background: rgba(255, 250, 235, .7); border: 1px solid #c9ab76; border-radius: 4px; padding: .1rem .45rem .1rem .2rem;
}
.res.full { color: var(--danger); border-color: var(--danger); }
.notice { margin: 0; background: #f3e4c1; border: 1px solid var(--frame); border-radius: 6px; padding: .45rem .7rem; box-shadow: 0 2px 4px rgba(0, 0, 0, .3); }
.notice.danger { border-color: var(--danger); background: #f6d9cc; color: var(--danger); font-weight: 700; }
.screen { min-height: 12rem; }
.server-time { text-align: right; font-size: .8rem; margin: 0; color: #e8d3a8; }
.allegiance { color: var(--danger); font-weight: 700; margin-left: .3rem; }
</style>
