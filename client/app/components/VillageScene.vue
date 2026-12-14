<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { SCENE_HEIGHT, SCENE_WIDTH, sceneKey, spriteBox, wallKind } from '~/utils/scene'
import type { Building } from '~/utils/village'

// The village as a picture: every building stands on its spot, grows with its level and opens its screen when
// clicked. Level badges, scaffolding and a countdown show what is being built. All art comes from the skin.
const { t } = useI18n()
const { icon } = useSkin()
const { village, now, offset } = useVillageState()

const base = computed(() => `/village/${village.value?.id}`)

// Names under the buildings can be switched off; the choice is kept on this device.
const showNames = ref(true)
onMounted(() => { showNames.value = localStorage.getItem('dk.sceneNames') !== 'off' })
function toggleNames() {
  showNames.value = !showNames.value
  localStorage.setItem('dk.sceneNames', showNames.value ? 'on' : 'off')
}

const rampart = computed(() => village.value?.buildings.find(b => b.key === 'rampart')?.level ?? 0)
const wall = computed(() => wallKind(rampart.value))

const hovered = ref<string | null>(null)

const firstBuild = computed(() => village.value?.buildQueue[0] ?? null)

interface Spot {
  b: Building
  box: ReturnType<typeof spriteBox>
  state: 'built' | 'buildable' | 'locked'
  upgrading: boolean
  status: string
}

// The countdown ticks every second on its own, so the spots are not rebuilt with every tick.
const countdown = computed(() =>
  firstBuild.value ? formatDuration(secondsUntil(firstBuild.value.finishesAt, now.value, offset.value)) : null)

const spots = computed<Spot[]>(() => {
  const v = village.value
  if (!v) return []
  return v.buildings.map((b) => {
    const upgrading = b.queuedLevel > b.level
    const state: Spot['state'] = b.level > 0 ? 'built' : b.missingRequirements.length ? 'locked' : 'buildable'
    let status: string
    if (upgrading) status = t('scene.upgrading', { level: b.queuedLevel })
    else if (state === 'locked') status = b.missingRequirements
      .map(r => t('village.requires', { building: t(`buildings.${r.building}.name`), level: r.level })).join('\n')
    else if (state === 'buildable') status = t('scene.canBuild')
    else if (!b.nextCost) status = t('village.maxed')
    else status = t('scene.open')
    return { b, box: spriteBox(b.key, b.level, b.maxLevel), state, upgrading, status }
  }).sort((a, c) => a.box.z - c.box.z)
})

// On a phone the picture is wider than the screen: start with the Keep in the middle.
const scroller = ref<HTMLElement | null>(null)
onMounted(() => {
  const el = scroller.value
  if (el && el.scrollWidth > el.clientWidth) el.scrollLeft = (el.scrollWidth - el.clientWidth) / 2
})
</script>

<template>
  <section v-if="village" class="scene-box">
    <header class="scene-head bar-head">
      <h2>{{ village.name }}</h2>
      <button type="button" class="names-toggle" :aria-pressed="showNames" @click="toggleNames">
        <span class="check" aria-hidden="true">{{ showNames ? '✓' : '' }}</span> {{ t('scene.names') }}
      </button>
    </header>
    <div ref="scroller" class="scene-scroll">
      <div class="scene" :class="{ 'hide-names': !showNames }" :style="{ aspectRatio: `${SCENE_WIDTH} / ${SCENE_HEIGHT}` }">
        <img class="layer" :src="icon('scene.ground')" alt="" draggable="false">
        <img v-if="wall !== 'none'" class="layer" :src="icon(`scene.wall.${wall}`)" alt="" draggable="false">
        <NuxtLink
          v-for="s in spots"
          :key="s.b.key"
          :to="`${base}/building/${s.b.key}`"
          class="spot"
          :class="[s.state, { upgrading: s.upgrading, hovered: hovered === s.b.key }]"
          :style="{ left: `${s.box.left}%`, top: `${s.box.top}%`, width: `${s.box.width}%`, zIndex: s.box.z }"
          @focus="hovered = s.b.key"
          @blur="hovered = null"
          :aria-label="`${t(`buildings.${s.b.key}.name`)}, ${s.b.level > 0 ? t('village.level', { level: s.b.level }) : t('village.notBuilt')}. ${s.status}`"
        >
          <img class="sprite" :src="icon(sceneKey(s.b.key, s.b.level, s.b.maxLevel))" alt="" draggable="false">
          <img v-if="s.upgrading" class="sprite scaffold" :src="icon('scene.scaffold')" alt="" draggable="false">
          <span class="hit" @mouseenter="hovered = s.b.key" @mouseleave="hovered = null" />
        </NuxtLink>
        <!-- Badges, names and tips sit in their own layer above every picture, so no building hides another's label. -->
        <div class="overlay" aria-hidden="true">
          <div
            v-for="s in spots"
            :key="s.b.key"
            class="mark"
            :class="[s.state, { upgrading: s.upgrading, hovered: hovered === s.b.key }]"
            :style="{ left: `${s.box.left}%`, top: `${s.box.top}%`, width: `${s.box.width}%` }"
          >
            <span class="badge" :class="{ busy: s.upgrading }" :style="{ top: `${s.box.badge}%` }">
              <template v-if="s.state === 'locked'">
                <svg viewBox="0 0 16 16" width="11" height="11" aria-hidden="true"><path d="M4 7V5a4 4 0 0 1 8 0v2h1v8H3V7zm2 0h4V5a2 2 0 0 0-4 0z" fill="currentColor" /></svg>
              </template>
              <template v-else-if="s.state === 'buildable' && !s.upgrading">+</template>
              <template v-else>{{ s.b.level }}<small v-if="s.upgrading">›{{ s.b.queuedLevel }}</small></template>
              <span v-if="countdown && firstBuild?.building === s.b.key" class="timer">{{ countdown }}</span>
            </span>
            <span class="name">{{ t(`buildings.${s.b.key}.name`) }}</span>
            <span class="tip" role="tooltip">
              <strong>{{ t(`buildings.${s.b.key}.name`) }}</strong>
              <span>{{ s.b.level > 0 ? t('village.level', { level: s.b.level }) : t('village.notBuilt') }}</span>
              <em>{{ s.status }}</em>
            </span>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.scene-box { border: 1px solid var(--line); border-radius: var(--radius-sm); overflow: hidden; background: var(--panel); box-shadow: var(--shadow); }
.scene-head { display: flex; align-items: center; justify-content: space-between; gap: .5rem; padding: .3rem .6rem; border-bottom: 1px solid var(--frame); }
.scene-head h2 { margin: 0; font-size: 1.05rem; }
.names-toggle {
  display: inline-flex; align-items: center; gap: .3rem; padding: .15rem .55rem; font-size: .8rem;
  background: rgba(255, 250, 235, .7); color: #4e1208; border: 1px solid #b08a52; text-shadow: none; box-shadow: none;
}
.names-toggle:hover:not(:disabled) { background: #fff7e2; }
.check { display: inline-grid; place-items: center; width: .95rem; height: .95rem; border: 1px solid #8a6230; border-radius: 3px; background: #fffaf0; font-size: .7rem; }

.scene-scroll { overflow-x: auto; overscroll-behavior-x: contain; scrollbar-width: thin; }
.scene { position: relative; width: 100%; min-width: 640px; user-select: none; -webkit-user-select: none; overflow: hidden; background: #8fb35e; }
.layer { position: absolute; inset: 0; width: 100%; height: 100%; pointer-events: none; }

.spot {
  position: absolute; display: block; aspect-ratio: 240 / 200; transform: translate(-50%, -91%);
  text-decoration: none; color: var(--ink); pointer-events: none; -webkit-tap-highlight-color: transparent;
}
.sprite { position: absolute; inset: 0; width: 100%; height: 100%; transition: transform .18s ease, filter .18s ease; transform-origin: 50% 91%; }
.scaffold { opacity: .95; }
/* Only the lower middle of a picture reacts, so neighbouring buildings don't steal each other's clicks. */
.hit { position: absolute; left: 14%; right: 14%; top: 22%; bottom: 0; pointer-events: auto; cursor: pointer; border-radius: 40%; }
.spot.hovered .sprite, .spot:focus-visible .sprite { transform: scale(1.06); filter: drop-shadow(0 0 6px rgba(255, 226, 140, .95)) brightness(1.06); }
.spot:focus-visible { outline: none; }
.spot:focus-visible .hit { outline: 3px solid #f0c873; }
.spot.locked .sprite { opacity: .55; }
.overlay { position: absolute; inset: 0; z-index: 2000; pointer-events: none; }
.mark { position: absolute; aspect-ratio: 240 / 200; transform: translate(-50%, -91%); }
.mark.hovered { z-index: 1; }
.spot.buildable .sprite { opacity: .85; }

.badge {
  position: absolute; left: 50%; top: 30%; transform: translate(-50%, -50%); pointer-events: none;
  min-width: 1.55rem; height: 1.55rem; padding: 0 .3rem; display: grid; place-items: center; grid-auto-flow: column; gap: .1rem;
  background: linear-gradient(#4f8a3c, #2f5f24); color: #fff; font-weight: 800; font-size: .85rem; line-height: 1;
  border: 1.5px solid #e9f3d2; border-radius: 5px; box-shadow: 0 2px 3px rgba(0, 0, 0, .45); font-variant-numeric: tabular-nums;
}
.badge small { font-size: .72rem; color: #ffe39a; }
.mark.buildable .badge { background: linear-gradient(#c99a3a, #8f6420); }
.mark.locked .badge { background: linear-gradient(#8c8478, #5f584f); }
.badge.busy { background: linear-gradient(#b8862f, #7c4f14); border-color: #ffe39a; }
.timer {
  position: absolute; top: 100%; left: 50%; transform: translate(-50%, 3px); padding: .05rem .3rem; border-radius: 4px;
  background: rgba(30, 20, 11, .85); color: #ffe39a; font-size: .7rem; font-weight: 700; white-space: nowrap;
}
.name {
  position: absolute; left: 50%; top: 100%; transform: translate(-50%, -2px); pointer-events: none; white-space: nowrap;
  padding: .05rem .4rem; border-radius: 4px; font-size: .72rem; font-weight: 700;
  background: rgba(255, 248, 230, .9); border: 1px solid rgba(107, 68, 34, .5); box-shadow: 0 1px 2px rgba(0, 0, 0, .3);
}
.hide-names .name { display: none; }
.mark.locked .name { color: var(--muted); }
.tip {
  position: absolute; left: 50%; bottom: 100%; transform: translate(-50%, 0); z-index: 5; display: none; pointer-events: none;
  min-width: 11rem; max-width: 16rem; padding: .4rem .55rem; border-radius: 6px; text-align: center;
  background: #fbf3df; border: 1px solid var(--frame); box-shadow: 0 4px 12px rgba(0, 0, 0, .4); font-size: .8rem;
}
.tip strong, .tip span, .tip em { display: block; }
.tip em { color: var(--muted); margin-top: .15rem; white-space: pre-line; }
@media (hover: hover) {
  .mark.hovered .tip { display: block; }
  .mark.hovered .name { display: none; }
}
@media (max-width: 700px) {
  .badge { min-width: 1.35rem; height: 1.35rem; font-size: .78rem; }
}
@media (prefers-reduced-motion: reduce) {
  .sprite { transition: none; }
}
</style>
