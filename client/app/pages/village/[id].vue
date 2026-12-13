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

// On phones the building menu is one row that scrolls sideways: keep the open building in view.
const buildingMenu = ref<HTMLElement | null>(null)
function revealActiveBuilding() {
  const nav = buildingMenu.value
  const a = nav?.querySelector<HTMLElement>('a.active')
  if (!nav || !a || nav.scrollWidth <= nav.clientWidth) return
  nav.scrollLeft = a.offsetLeft - (nav.clientWidth - a.offsetWidth) / 2
}
watch(() => route.path, () => nextTick(revealActiveBuilding))
onMounted(() => setTimeout(revealActiveBuilding, 300))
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

// The main menu, shared by the top bar (desktop) and the bottom tab bar (phone).
const menu = computed(() => {
  const v = village.value
  return [
    { key: 'overview', to: base.value, icon: 'village.default', label: t('game.overview'), exact: true, count: 0 },
    { key: 'map', to: `${base.value}/map`, icon: 'nav.map', label: t('village.map'), count: 0 },
    { key: 'troops', to: `${base.value}/troops`, icon: 'nav.troops', label: t('village.troops'), count: incomingAttacks.value.length },
    { key: 'reports', to: `${base.value}/reports`, icon: 'nav.reports', label: t('reports.title'), count: v?.unreadReports ?? 0 },
    { key: 'messages', to: `${base.value}/messages`, icon: 'nav.messages', label: t('messages.title'), count: v?.unreadMessages ?? 0 },
    { key: 'tribe', to: `${base.value}/tribe`, icon: 'nav.tribe', label: t('tribe.title'), count: v?.tribeNotices ?? 0 },
    { key: 'ranking', to: `${base.value}/ranking`, icon: 'nav.ranking', label: t('ranking.title'), count: 0 },
    ...(v?.playerId ? [{ key: 'profile', to: `${base.value}/player/${v.playerId}`, icon: 'action.player', label: t('game.profile'), count: 0 }] : []),
  ]
})
// On a phone the first four items sit in the tab bar; the rest open from "More".
const PHONE_TABS = 4
const phoneTabs = computed(() => menu.value.slice(0, PHONE_TABS))
const phoneMore = computed(() => menu.value.slice(PHONE_TABS))
const moreCount = computed(() => phoneMore.value.reduce((s, m) => s + m.count, 0))
const moreOpen = ref(false)
const moreActive = computed(() => phoneMore.value.some(m => route.path.startsWith(m.to)))
watch(() => route.fullPath, () => { moreOpen.value = false })

function isActive(m: { to: string; exact?: boolean }) {
  return m.exact ? route.path === m.to || route.path === `${m.to}/` : route.path.startsWith(m.to)
}

/** How full the storehouse is for one resource, 0 to 100. */
function fill(key: 'timber' | 'stone' | 'ore') {
  const v = village.value
  const c = current.value
  if (!v || !c || v.storageCapacity <= 0) return 0
  return Math.min(100, (c[key] / v.storageCapacity) * 100)
}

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
        <NuxtLink v-for="m in menu" :key="m.key" :to="m.to" class="top-btn" :class="{ active: isActive(m), alert: m.key === 'troops' && m.count }">
          <GameIcon :name="m.icon" :size="22" /> <span>{{ m.label }}</span><span v-if="m.count" class="count">{{ m.count }}</span>
        </NuxtLink>
      </div>
    </nav>

    <div class="game-frame">
      <nav ref="buildingMenu" class="building-menu">
        <NuxtLink v-for="b in builtBuildings" :key="b.key" :to="`${base}/building/${b.key}`" active-class="active">
          <GameIcon :name="`building.${b.key}`" :size="24" /> {{ t(`buildings.${b.key}.name`) }}
        </NuxtLink>
      </nav>

      <div class="village-bar">
        <NuxtLink :to="base" class="village-name">
          <strong>{{ village.name }}</strong> <span class="coords">{{ t('village.coords', { x: village.x, y: village.y }) }}</span>
          <small class="muted">{{ t('map.points', { points: village.points }) }}</small>
          <small class="cap-phone muted">{{ t('village.capacity', { amount: village.storageCapacity.toLocaleString(locale) }) }}</small>
          <small v-if="village.allegiance < 100" class="allegiance" :title="t('village.allegiance')">⚑ {{ village.allegiance }}</small>
        </NuxtLink>
        <div class="resource-strip">
          <span v-for="key in RESOURCE_KEYS" :key="key" class="res" :class="{ full: current[key] >= village.storageCapacity }"
                :title="`${t(`resources.${key}`)} · ${t('village.perHour', { amount: Math.round(village.productionPerHour[key]) })} · ${t('village.inStore', { amount: Math.floor(current[key]), capacity: village.storageCapacity })}`">
            <GameIcon :name="`resource.${key}`" :size="24" :label="t(`resources.${key}`)" />
            <span class="res-num">{{ Math.floor(current[key]).toLocaleString(locale) }}</span>
            <span class="res-fill" :style="{ width: `${fill(key)}%` }" aria-hidden="true" />
          </span>
          <span class="res store" :title="t('village.capacity', { amount: village.storageCapacity })">
            <GameIcon name="building.storehouse" :size="24" /> <span class="res-num">{{ village.storageCapacity.toLocaleString(locale) }}</span>
          </span>
          <span class="res pop" :class="{ full: village.population.used >= village.population.cap }" :title="t('village.population')">
            <GameIcon name="resource.population" :size="24" :label="t('village.population')" />
            <span class="res-num">{{ village.population.used }}/{{ village.population.cap }}</span>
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

    <nav class="tab-bar" :aria-label="t('game.menu')">
      <NuxtLink v-for="m in phoneTabs" :key="m.key" :to="m.to" class="tab" :class="{ active: isActive(m) && !moreOpen }">
        <GameIcon :name="m.icon" :size="26" /><span>{{ m.label }}</span><span v-if="m.count" class="count">{{ m.count }}</span>
      </NuxtLink>
      <button type="button" class="tab" :class="{ active: moreOpen || moreActive }" :aria-expanded="moreOpen" @click="moreOpen = !moreOpen">
        <GameIcon name="nav.more" :size="26" /><span>{{ t('game.more') }}</span><span v-if="moreCount" class="count">{{ moreCount }}</span>
      </button>
    </nav>
    <Transition name="sheet">
      <div v-if="moreOpen" class="more-sheet" @click.self="moreOpen = false">
        <div class="more-panel">
          <NuxtLink v-for="m in phoneMore" :key="m.key" :to="m.to" class="more-item" :class="{ active: isActive(m) }">
            <GameIcon :name="m.icon" :size="30" /><span>{{ m.label }}</span><span v-if="m.count" class="count">{{ m.count }}</span>
          </NuxtLink>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.game { display: grid; gap: .7rem; align-content: start; }
.top-bar {
  position: sticky; top: 0; z-index: 3000;
  background: linear-gradient(rgba(138, 36, 18, .97), rgba(78, 18, 8, .97));
  border-bottom: 1px solid rgba(0, 0, 0, .55);
  box-shadow: inset 0 -1px 0 rgba(255, 210, 140, .16), 0 6px 18px rgba(0, 0, 0, .4);
  backdrop-filter: blur(8px);
}
.top-buttons { display: flex; flex-wrap: wrap; gap: .25rem; justify-content: center; padding: .45rem .6rem; }
.top-btn {
  position: relative; display: inline-flex; align-items: center; gap: .45rem; padding: .38rem .85rem .38rem .6rem; flex: none;
  color: #f6e3bd; text-decoration: none; font-weight: 700; font-size: .95rem; letter-spacing: .01em;
  background: transparent; border: 1px solid transparent; border-radius: 10px;
  text-shadow: 0 1px 1px rgba(0, 0, 0, .5); transition: background .15s, border-color .15s, color .15s, transform .08s;
}
.top-btn:hover { background: rgba(255, 225, 170, .1); border-color: rgba(255, 225, 170, .18); color: #fff6e0; }
.top-btn:active { transform: translateY(1px); }
.top-btn.active {
  background: linear-gradient(rgba(255, 228, 170, .26), rgba(255, 228, 170, .12)); border-color: rgba(245, 214, 138, .55); color: #fff8e6;
  box-shadow: inset 0 1px 0 rgba(255, 240, 200, .3), 0 2px 8px rgba(0, 0, 0, .25);
}
.top-btn.alert { border-color: rgba(255, 138, 106, .7); }
.count { min-width: 1.3rem; padding: 0 .38rem; border-radius: 1rem; background: var(--gold); color: #3a1206; font-size: .76rem; line-height: 1.3rem; text-align: center; text-shadow: none; font-weight: 800; }
.alert .count { background: #e5452f; color: #fff; }
.game-frame { width: 100%; max-width: 1200px; margin: 0 auto; padding: .25rem .75rem 1.25rem; display: grid; grid-template-columns: minmax(0, 1fr); gap: .7rem; align-content: start; }
.building-menu, .village-bar, .notice {
  background: rgba(252, 245, 230, .96); border: 1px solid rgba(107, 68, 34, .35); border-radius: 12px;
  box-shadow: inset 0 1px 0 #fff, 0 4px 14px rgba(0, 0, 0, .28);
}
.building-menu { display: flex; flex-wrap: wrap; gap: .15rem; white-space: nowrap; padding: .3rem; }
.building-menu a {
  display: inline-flex; align-items: center; gap: .4rem; padding: .32rem .65rem .32rem .45rem; border-radius: 8px;
  text-decoration: none; font-weight: 700; flex: none; color: #4a2c14; font-size: .92rem; transition: background .12s, color .12s;
}
.building-menu a:hover { background: var(--tint); color: var(--accent); }
.building-menu a.active { background: linear-gradient(#a3301a, #7c1f10); color: #fff4dc; box-shadow: inset 0 1px 0 rgba(255, 220, 180, .3), 0 2px 6px rgba(124, 31, 16, .3); }
.village-bar { display: flex; flex-wrap: wrap; gap: .4rem .8rem; justify-content: space-between; align-items: center; padding: .45rem .5rem .45rem .8rem; }
.village-name { color: var(--ink); text-decoration: none; display: flex; gap: .45rem; align-items: baseline; flex-wrap: wrap; font-size: 1.05rem; }
.village-name:hover { color: var(--accent); }
.village-name strong { font-family: var(--display-font); font-size: 1.3rem; }
.coords { font-weight: 700; color: var(--muted); }
.resource-strip { display: flex; flex-wrap: wrap; gap: .35rem; }
.res {
  position: relative; overflow: hidden; display: inline-flex; align-items: center; gap: .35rem; font-weight: 700; font-variant-numeric: tabular-nums; font-size: 1rem;
  background: #fffdf7; border: 1px solid var(--line); border-radius: 9px; padding: .2rem .6rem .3rem .3rem; box-shadow: var(--shadow-sm);
}
.res-fill { position: absolute; left: 0; bottom: 0; height: 3px; border-radius: 0 3px 3px 0; background: linear-gradient(90deg, #6f9a3c, #9cc45a); transition: width .6s; }
.res.full { color: var(--danger); border-color: rgba(176, 35, 26, .5); background: #fff6f2; }
.res.full .res-fill { background: var(--danger); }
.notice { margin: 0; padding: .55rem .85rem; display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.notice.danger { border-color: rgba(176, 35, 26, .6); background: #fbe6de; color: var(--danger); font-weight: 700; }
.screen { min-height: 12rem; }
.server-time { text-align: right; font-size: .8rem; margin: 0; color: #cdb68c; font-variant-numeric: tabular-nums; }
.allegiance { color: var(--danger); font-weight: 700; margin-left: .3rem; }
.cap-phone { display: none; }

/* Phone: a tab bar at the bottom instead of the top menu, and a compact resource row. */
.tab-bar, .more-sheet { display: none; }
@media (max-width: 700px) {
  .top-bar { display: none; }
  .game { padding-top: .5rem; }
  .game-frame { padding: 0 .4rem .6rem; gap: .45rem; }
  .tab-bar {
    position: fixed; left: 0; right: 0; bottom: 0; z-index: 3000; display: grid; grid-template-columns: repeat(5, 1fr);
    padding: .25rem .2rem calc(.25rem + env(safe-area-inset-bottom));
    background: linear-gradient(rgba(110, 28, 12, .97), rgba(58, 13, 5, .98)); border-top: 1px solid rgba(255, 210, 140, .25); box-shadow: 0 -6px 18px rgba(0, 0, 0, .4); backdrop-filter: blur(8px);
  }
  .tab {
    position: relative; display: grid; justify-items: center; gap: .1rem; padding: .25rem 0; min-height: 3.2rem;
    color: #f0dcae; text-decoration: none; font-size: .68rem; font-weight: 700; text-shadow: 0 1px 1px #000;
    background: none; border: 0; border-radius: 8px; box-shadow: none; cursor: pointer;
  }
  .tab:hover:not(:disabled) { background: rgba(255, 220, 160, .08); }
  .tab.active { background: linear-gradient(rgba(240, 200, 115, .3), rgba(240, 200, 115, .12)); color: #fff6dc; }
  .tab span:not(.count) { max-width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; padding: 0 .15rem; }
  .tab .count { position: absolute; top: .05rem; left: 55%; font-size: .68rem; min-width: 1.1rem; line-height: 1.1rem; }
  .more-sheet { display: block; position: fixed; inset: 0; z-index: 2900; background: rgba(20, 10, 4, .45); }
  .more-panel {
    position: absolute; left: .5rem; right: .5rem; bottom: calc(4.4rem + env(safe-area-inset-bottom)); display: grid; grid-template-columns: repeat(2, 1fr); gap: .4rem;
    padding: .6rem; background: var(--sheet); border: 1px solid rgba(107, 68, 34, .4); border-radius: 16px; box-shadow: var(--shadow-lg);
  }
  .more-item {
    display: flex; align-items: center; gap: .5rem; padding: .6rem .7rem; border-radius: 8px; text-decoration: none; font-weight: 700;
    color: var(--ink); background: var(--panel); border: 1px solid var(--line);
  }
  .more-item.active { border-color: var(--accent); background: #f6e2c4; }
  .more-item .count { margin-left: auto; }
  .sheet-enter-active, .sheet-leave-active { transition: opacity .15s; }
  .sheet-enter-from, .sheet-leave-to { opacity: 0; }

  /* one row that scrolls sideways, so the screen starts higher up */
  .building-menu {
    position: relative; display: flex; flex-wrap: nowrap; overflow-x: auto; gap: .1rem; padding: .15rem; scrollbar-width: none;
    scroll-snap-type: x proximity; overscroll-behavior-x: contain;
    mask-image: linear-gradient(90deg, #000 calc(100% - 1.5rem), transparent);
  }
  .building-menu::-webkit-scrollbar { display: none; }
  .building-menu a {
    flex: none; width: 4.1rem; display: grid; justify-items: center; gap: .05rem; padding: .25rem .05rem; font-size: .62rem;
    white-space: normal; text-align: center; line-height: 1.05; scroll-snap-align: start;
  }
  .building-menu a :deep(img) { width: 22px; height: 22px; }
  .village-bar { padding: .35rem .4rem; }
  .notice { padding: .4rem .6rem; font-size: .85rem; gap: .2rem .5rem; }
  .village-name { font-size: .95rem; }
  .resource-strip { display: grid; grid-template-columns: repeat(3, 1fr) auto; width: 100%; gap: .25rem; }
  .res { font-size: .85rem; padding: .1rem .3rem .2rem .15rem; gap: .2rem; justify-content: center; }
  .res :deep(img) { width: 20px; height: 20px; }
  .res.store { display: none; }
  .cap-phone { display: inline; }
}
</style>
