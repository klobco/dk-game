<script setup lang="ts">
import {
  BLOCK, MAP_COLOURS, blockKey, blocksFor, clampCoord, distance, scenery, sceneryIcon, villageKind, villageTier,
  type MapVillage, type VillageKind,
} from '~/utils/map'

interface MapView {
  worldId: number
  mapSize: number
  x: number
  y: number
  radius: number
  villages: MapVillage[]
}

const route = useRoute()
const { t } = useI18n()
const displayName = useVillageName()
const { icon } = useSkin()
const { village: home } = useVillageState()
const worldId = computed(() => home.value?.worldId ?? 1)
const { bonusText } = useBonuses(() => home.value?.worldId)
// Distances are measured from, and attacks sent from, the village the player is in.
const from = computed(() => (home.value ? { x: home.value.x, y: home.value.y } : null))
const fromVillage = computed(() => home.value?.id ?? null)

const mapSize = ref(500)
const error = ref<unknown>(null)
const jumpX = ref<number | null>(null)
const jumpY = ref<number | null>(null)

// Camera: the tile at the centre of the map, fractional while dragging. Kept per village while the game is
// open, so coming back to the map shows the same place. It never goes into the URL: changing the URL
// would rebuild the whole screen.
const saved = useState<{ x: number; y: number } | null>(`map-cam-${route.params.id}`, () => null)
const cam = reactive({ x: 250, y: 250 })
const viewport = ref<HTMLElement | null>(null)
const vw = ref(600)
const vh = ref(450)
const tile = ref(52)

// ---- Villages, loaded in blocks of BLOCK x BLOCK tiles as they come into view ----
const villages = shallowRef(new Map<string, MapVillage>())
const loaded = new Set<string>()
const loading = new Set<string>()

async function loadBlock(bx: number, by: number) {
  const key = blockKey(bx, by)
  if (loaded.has(key) || loading.has(key)) return
  loading.add(key)
  const half = BLOCK / 2
  try {
    const view = await api<MapView>(`/api/worlds/${worldId.value}/map?x=${bx * BLOCK + half}&y=${by * BLOCK + half}&radius=${half}`)
    mapSize.value = view.mapSize
    const next = new Map(villages.value)
    for (const v of view.villages) next.set(`${v.x}:${v.y}`, v)
    villages.value = next
    loaded.add(key)
    error.value = null
  } catch (e) {
    error.value = e
  } finally {
    loading.delete(key)
  }
}

// ---- What is visible ----
const tilesWide = computed(() => vw.value / tile.value)
const tilesHigh = computed(() => vh.value / tile.value)
// A string, so the tile list below only rebuilds when the visible range of whole tiles changes.
const rangeKey = computed(() => {
  const x1 = Math.max(0, Math.floor(cam.x + 0.5 - tilesWide.value / 2) - 1)
  const y1 = Math.max(0, Math.floor(cam.y + 0.5 - tilesHigh.value / 2) - 1)
  const x2 = Math.min(mapSize.value - 1, Math.ceil(cam.x + 0.5 + tilesWide.value / 2))
  const y2 = Math.min(mapSize.value - 1, Math.ceil(cam.y + 0.5 + tilesHigh.value / 2))
  return `${x1}:${y1}:${x2}:${y2}`
})
const range = computed(() => {
  const [x1, y1, x2, y2] = rangeKey.value.split(':').map(Number) as [number, number, number, number]
  return { x1, y1, x2, y2 }
})

// Load what is in view, plus one block around it, so dragging rarely shows villages popping in.
let loadTimer: ReturnType<typeof setTimeout> | undefined
watch(rangeKey, () => {
  clearTimeout(loadTimer)
  loadTimer = setTimeout(() => {
    const r = range.value
    const pad = BLOCK / 2
    for (const b of blocksFor(Math.max(0, r.x1 - pad), Math.max(0, r.y1 - pad), r.x2 + pad, r.y2 + pad)) loadBlock(b.bx, b.by)
  }, 60)
}, { immediate: true })

interface Item { x: number; y: number; village: MapVillage | null; kind: VillageKind | null; picture: string }
const items = computed<Item[]>(() => {
  const r = range.value
  const out: Item[] = []
  for (let y = r.y1; y <= r.y2; y++) {
    for (let x = r.x1; x <= r.x2; x++) {
      const v = villages.value.get(`${x}:${y}`) ?? null
      if (v) out.push({ x, y, village: v, kind: villageKind(v, fromVillage.value), picture: `map.village.${villageTier(v.points)}` })
      else {
        const s = scenery(x, y)
        if (s) out.push({ x, y, village: null, kind: null, picture: sceneryIcon(s, x, y) })
      }
    }
  }
  return out
})

// The world layer is moved under the viewport; tile (x, y) sits at (x * tile, y * tile) inside it.
// Offsets are whole pixels so the pictures stay sharp.
const offsetX = computed(() => Math.round(vw.value / 2 - (cam.x + 0.5) * tile.value))
const offsetY = computed(() => Math.round(vh.value / 2 - (cam.y + 0.5) * tile.value))
const layerStyle = computed(() => ({
  width: `${mapSize.value * tile.value}px`,
  height: `${mapSize.value * tile.value}px`,
  transform: `translate3d(${offsetX.value}px, ${offsetY.value}px, 0)`,
  '--tile': `${tile.value}px`,
  // Grass texture from the skin; one picture covers 4 x 4 tiles. No grid lines: coordinates are on the edges.
  backgroundImage: `url(${icon('map.ground')})`,
  backgroundSize: `${tile.value * 4}px ${tile.value * 4}px`,
}))
// Pictures are a bit larger than a tile so forests join and big villages fill their tile.
const pictureSize = computed(() => Math.round(tile.value * 1.08))

const xLabels = computed(() => {
  const out: number[] = []
  for (let x = range.value.x1; x <= range.value.x2; x++) out.push(x)
  return out
})
const yLabels = computed(() => {
  const out: number[] = []
  for (let y = range.value.y1; y <= range.value.y2; y++) out.push(y)
  return out
})

// ---- Moving around ----
function setCam(x: number, y: number) {
  cam.x = Math.min(mapSize.value - 1, Math.max(0, x))
  cam.y = Math.min(mapSize.value - 1, Math.max(0, y))
  saved.value = { x: cam.x, y: cam.y }
}

let anim = 0
// Glide to a tile instead of jumping, so the player keeps their bearings.
function glideTo(x: number, y: number, ms = 220) {
  cancelAnimationFrame(anim)
  const sx = cam.x
  const sy = cam.y
  const tx = clampCoord(x, mapSize.value)
  const ty = clampCoord(y, mapSize.value)
  const start = performance.now()
  const step = (now: number) => {
    const p = Math.min(1, (now - start) / ms)
    const e = 1 - (1 - p) ** 3
    setCam(sx + (tx - sx) * e, sy + (ty - sy) * e)
    if (p < 1) anim = requestAnimationFrame(step)
  }
  anim = requestAnimationFrame(step)
}

function centreOn(x: number, y: number) {
  cancelAnimationFrame(anim)
  setCam(clampCoord(x, mapSize.value), clampCoord(y, mapSize.value))
}

function pan(dx: number, dy: number) {
  glideTo(cam.x + dx * Math.max(1, Math.floor(tilesWide.value / 2)), cam.y + dy * Math.max(1, Math.floor(tilesHigh.value / 2)))
}

function jump() {
  if (jumpX.value == null || jumpY.value == null) return
  glideTo(jumpX.value, jumpY.value, 300)
}

// Hold the left mouse button (or a finger) and drag. The map follows the pointer exactly, frame by frame.
// A press that barely moves is a click on a tile.
let drag: { id: number; sx: number; sy: number; cx: number; cy: number; moved: boolean } | null = null
const dragging = ref(false)
let moveFrame = 0
let lastPointer: { x: number; y: number } | null = null

function onDown(e: PointerEvent) {
  if (e.pointerType === 'mouse' && e.button !== 0) return
  cancelAnimationFrame(anim)
  drag = { id: e.pointerId, sx: e.clientX, sy: e.clientY, cx: cam.x, cy: cam.y, moved: false }
}

function applyDrag() {
  moveFrame = 0
  if (!drag || !lastPointer) return
  setCam(drag.cx - (lastPointer.x - drag.sx) / tile.value, drag.cy - (lastPointer.y - drag.sy) / tile.value)
}

function onMove(e: PointerEvent) {
  if (!drag || e.pointerId !== drag.id) return
  if (!drag.moved) {
    if (Math.hypot(e.clientX - drag.sx, e.clientY - drag.sy) < 5) return
    // Start from where the pointer is now, so the map does not jump by the dead zone.
    drag.moved = true
    drag.sx = e.clientX
    drag.sy = e.clientY
    dragging.value = true
    viewport.value?.setPointerCapture(e.pointerId)
  }
  lastPointer = { x: e.clientX, y: e.clientY }
  if (!moveFrame) moveFrame = requestAnimationFrame(applyDrag)
}

function onUp(e: PointerEvent) {
  if (!drag || e.pointerId !== drag.id) return
  const wasClick = !drag.moved
  if (moveFrame) {
    cancelAnimationFrame(moveFrame)
    applyDrag()
  }
  drag = null
  lastPointer = null
  dragging.value = false
  if (wasClick) clickAt(e.clientX, e.clientY)
}

function onCancel() {
  drag = null
  lastPointer = null
  dragging.value = false
}

function onKey(e: KeyboardEvent) {
  if (e.key === 'Escape') {
    closeMenu()
    return
  }
  const moves: Record<string, [number, number]> = { ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] }
  const m = moves[e.key]
  if (!m) return
  e.preventDefault()
  glideTo(Math.round(cam.x) + m[0], Math.round(cam.y) + m[1], 120)
}

// ---- Clicking a village opens a ring of actions around it ----
const menu = ref<{ x: number; y: number } | null>(null)
const infoOpen = ref(false)
const pickedEmpty = ref<{ x: number; y: number } | null>(null)
const menuVillage = computed(() => (menu.value ? villages.value.get(`${menu.value.x}:${menu.value.y}`) ?? null : null))

function clickAt(clientX: number, clientY: number) {
  const rect = viewport.value!.getBoundingClientRect()
  const x = Math.floor((clientX - rect.left - offsetX.value) / tile.value)
  const y = Math.floor((clientY - rect.top - offsetY.value) / tile.value)
  if (x < 0 || y < 0 || x >= mapSize.value || y >= mapSize.value) return
  if (villages.value.has(`${x}:${y}`)) {
    const same = menu.value?.x === x && menu.value?.y === y
    menu.value = same ? null : { x, y }
    infoOpen.value = false
    pickedEmpty.value = null
    // Bring a village near the edge into view so its ring fits.
    const px = clientX - rect.left
    const py = clientY - rect.top
    const margin = tile.value * 1.6
    if (!same && (px < margin || py < margin || px > vw.value - margin || py > vh.value - margin)) glideTo(x, y)
  } else {
    closeMenu()
    pickedEmpty.value = { x, y }
  }
}

function closeMenu() {
  menu.value = null
  infoOpen.value = false
}

interface Action { key: string; icon: string; label: string; to?: string | { path: string; query: Record<string, string | number> }; onClick?: () => void }
const actions = computed<Action[]>(() => {
  const v = menuVillage.value
  if (!v) return []
  const list: Action[] = [{ key: 'info', icon: 'action.info', label: t('map.action.info'), onClick: () => { infoOpen.value = !infoOpen.value } }]
  if (v.playerId != null) list.push({ key: 'player', icon: 'action.player', label: t('map.action.player'), to: `/village/${route.params.id}/player/${v.playerId}` })
  if (v.own && v.id !== fromVillage.value) list.push({ key: 'open', icon: 'action.open', label: t('map.openVillage'), to: `/village/${v.id}` })
  if (fromVillage.value && v.id !== fromVillage.value) {
    if (!v.own && !v.protectedPlayer) {
      list.push({ key: 'attack', icon: 'action.attack', label: t('map.action.attack'), to: { path: `/village/${fromVillage.value}/send`, query: { x: v.x, y: v.y, kind: 'attack' } } })
    }
    list.push({ key: 'support', icon: 'action.support', label: t('map.action.support'), to: { path: `/village/${fromVillage.value}/send`, query: { x: v.x, y: v.y, kind: 'support' } } })
    list.push({ key: 'trade', icon: 'action.trade', label: t('map.action.trade'), to: { path: `/village/${fromVillage.value}/building/market`, query: { x: v.x, y: v.y } } })
  }
  return list
})

// Buttons sit on a circle around the village, starting at the top-left like a clock face.
function actionStyle(i: number, n: number) {
  const r = tile.value * 0.95
  const start = n <= 2 ? -Math.PI / 2 - 0.5 : -Math.PI * 0.75
  const spread = n <= 1 ? 0 : Math.min(Math.PI * 1.5, (Math.PI * 2 * (n - 1)) / n)
  const a = start + (n <= 1 ? 0 : (spread * i) / (n - 1))
  return { transform: `translate(${Math.round(Math.cos(a) * r)}px, ${Math.round(Math.sin(a) * r)}px)` }
}

function itemLabel(item: Item) {
  const coords = t('village.coords', { x: item.x, y: item.y })
  return item.village ? `${displayName(item.village.name, item.village.bonus)} ${coords}` : coords
}

// ---- Size ----
let observer: ResizeObserver | null = null
function measure() {
  const el = viewport.value
  if (!el) return
  vw.value = el.clientWidth
  vh.value = el.clientHeight
  tile.value = el.clientWidth < 500 ? 44 : 52
}

function startAt() {
  const q = route.query
  if (q.x != null && q.y != null) return { x: Number(q.x), y: Number(q.y) }
  if (saved.value) return saved.value
  if (home.value) return { x: home.value.x, y: home.value.y }
  return { x: mapSize.value / 2, y: mapSize.value / 2 }
}

const start = startAt()
cam.x = clampCoord(start.x, mapSize.value)
cam.y = clampCoord(start.y, mapSize.value)

onMounted(() => {
  measure()
  observer = new ResizeObserver(measure)
  if (viewport.value) observer.observe(viewport.value)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  clearTimeout(loadTimer)
  cancelAnimationFrame(anim)
  cancelAnimationFrame(moveFrame)
})

const LEGEND: VillageKind[] = ['current', 'own', 'tribe', 'ally', 'nap', 'enemy', 'other', 'abandoned']
</script>

<template>
  <section class="map-page">
    <header class="map-head">
      <h1>{{ t('map.title') }}</h1>
      <span class="muted">{{ t('map.centre', { x: Math.round(cam.x), y: Math.round(cam.y) }) }}</span>
    </header>

    <FormErrors :error="error" />

    <div class="map-layout">
      <div class="main-col">
        <div class="frame">
          <button type="button" class="pan up" :aria-label="t('map.north')" @click="pan(0, -1)">▲</button>
          <button type="button" class="pan left" :aria-label="t('map.west')" @click="pan(-1, 0)">◀</button>
          <div
            ref="viewport"
            class="viewport"
            :class="{ dragging }"
            tabindex="0"
            :aria-label="t('map.dragHint')"
            @pointerdown="onDown"
            @pointermove="onMove"
            @pointerup="onUp"
            @pointercancel="onCancel"
            @keydown="onKey"
            @dragstart.prevent
          >
            <div class="layer" :style="layerStyle">
              <div
                v-for="item in items"
                :key="`${item.x}:${item.y}`"
                class="tile"
                :class="[item.kind, { scenery: !item.village, picked: menu && menu.x === item.x && menu.y === item.y }]"
                :style="{ transform: `translate(${item.x * tile}px, ${item.y * tile}px)` }"
                :title="item.village ? itemLabel(item) : undefined"
              >
                <GameIcon :name="item.picture" :size="pictureSize" />
                <template v-if="item.village">
                  <span class="flag" :style="{ '--flag': MAP_COLOURS[item.kind!] }" />
                  <span v-if="item.village.bonus" class="bonus-star" aria-hidden="true">★</span>
                </template>
              </div>

              <div v-if="pickedEmpty" class="tile picked-empty" :style="{ transform: `translate(${pickedEmpty.x * tile}px, ${pickedEmpty.y * tile}px)` }">
                <span class="coords-tag">{{ t('village.coords', { x: pickedEmpty.x, y: pickedEmpty.y }) }}</span>
              </div>

              <div
                v-if="menu && menuVillage"
                class="ring"
                :style="{ transform: `translate(${(menu.x + 0.5) * tile}px, ${(menu.y + 0.5) * tile}px)` }"
                @pointerdown.stop
              >
                <span class="ring-name">{{ displayName(menuVillage.name, menuVillage.bonus) }} {{ t('village.coords', { x: menuVillage.x, y: menuVillage.y }) }}</span>
                <template v-for="(a, i) in actions" :key="a.key">
                  <NuxtLink v-if="a.to" :to="a.to" class="ring-btn" :class="a.key" :style="actionStyle(i, actions.length)" :aria-label="a.label">
                    <GameIcon :name="a.icon" :size="22" />
                    <span class="ring-tip">{{ a.label }}</span>
                  </NuxtLink>
                  <button v-else type="button" class="ring-btn" :class="[a.key, { active: a.key === 'info' && infoOpen }]" :style="actionStyle(i, actions.length)" :aria-label="a.label" @click="a.onClick">
                    <GameIcon :name="a.icon" :size="22" />
                    <span class="ring-tip">{{ a.label }}</span>
                  </button>
                </template>
                <div v-if="infoOpen" class="info-card" :class="{ flip: menu.x > cam.x }">
                  <strong>{{ displayName(menuVillage.name, menuVillage.bonus) }}</strong>
                  <span v-if="menuVillage.abandoned">{{ menuVillage.bonus ? t('map.bonusVillage') : t('map.abandoned') }}</span>
                  <span v-else>
                    {{ t('map.ownerLabel') }}
                    <NuxtLink :to="`/village/${route.params.id}/player/${menuVillage.playerId}`">{{ menuVillage.playerName }}</NuxtLink>
                    <template v-if="menuVillage.own"> · {{ t('map.yours') }}</template>
                  </span>
                  <span v-if="menuVillage.tribeTag">
                    {{ t('map.tribeLabel') }} <TribeLink :tag="menuVillage.tribeTag" :id="menuVillage.tribeId" />
                    <template v-if="menuVillage.relation && !menuVillage.own"> · <span :style="{ color: MAP_COLOURS[menuVillage.relation] }" class="rel">{{ t(`map.legend.${menuVillage.relation}`) }}</span></template>
                  </span>
                  <span>{{ t('map.points', { points: menuVillage.points }) }}</span>
                  <span v-if="menuVillage.bonus" class="bonus-line">★ {{ bonusText(menuVillage.bonus) }}</span>
                  <span v-if="menuVillage.protectedPlayer">🛡 {{ t('map.protected') }}</span>
                  <span v-if="from" class="muted">{{ t('map.distance', { n: distance(from.x, from.y, menuVillage.x, menuVillage.y).toFixed(1) }) }}</span>
                </div>
              </div>
            </div>
            <div class="axis axis-y" aria-hidden="true">
              <span v-for="y in yLabels" :key="y" :style="{ transform: `translateY(${offsetY + y * tile}px)`, height: `${tile}px` }">{{ y }}</span>
            </div>
            <div class="axis axis-x" aria-hidden="true">
              <span v-for="x in xLabels" :key="x" :style="{ transform: `translateX(${offsetX + x * tile}px)`, width: `${tile}px` }">{{ x }}</span>
            </div>
          </div>
          <button type="button" class="pan right" :aria-label="t('map.east')" @click="pan(1, 0)">▶</button>
          <button type="button" class="pan down" :aria-label="t('map.south')" @click="pan(0, 1)">▼</button>
        </div>
        <p class="muted hint">{{ t('map.dragHint') }}</p>

        <ul class="legend">
          <li v-for="kind in LEGEND" :key="kind"><span class="swatch" :style="{ background: MAP_COLOURS[kind] }" /> {{ t(`map.legend.${kind}`) }}</li>
          <li><span class="legend-star">★</span> {{ t('map.legend.bonus') }}</li>
        </ul>
      </div>

      <aside class="side-col">
        <MiniMap
          :world-id="worldId"
          :map-size="mapSize"
          :centre="cam"
          :view-width="tilesWide"
          :view-height="tilesHigh"
          :current="from"
          @move="centreOn"
        />
        <h3 class="bar">{{ t('map.centreMap') }}</h3>
        <form class="jump" @submit.prevent="jump">
          <label>x: <input v-model.number="jumpX" type="number" inputmode="numeric" min="0" :max="mapSize - 1" /></label>
          <label>y: <input v-model.number="jumpY" type="number" inputmode="numeric" min="0" :max="mapSize - 1" /></label>
          <button type="submit">{{ t('map.go') }}</button>
        </form>
        <button v-if="from" type="button" class="secondary home" @click="glideTo(from.x, from.y, 300)">{{ t('map.backHome') }}</button>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.map-head { display: flex; flex-wrap: wrap; align-items: baseline; gap: .75rem; }
.map-head h1 { margin: 0; }
.map-layout { display: grid; gap: 1rem; margin-top: .75rem; }
@media (min-width: 900px) {
  .map-layout { grid-template-columns: minmax(0, 1fr) 300px; align-items: start; }
}
.frame {
  display: grid;
  grid-template-columns: 1.4rem minmax(0, 1fr) 1.4rem;
  grid-template-areas: ". up ." "left map right" ". down .";
  gap: .2rem;
  align-items: center;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 6px;
  padding: .2rem;
}
.pan { padding: 0; min-height: 1.4rem; background: transparent; color: var(--muted); border: none; font-size: .85rem; }
.pan:hover { color: var(--ink); }
.up { grid-area: up; }
.down { grid-area: down; }
.left { grid-area: left; height: 100%; }
.right { grid-area: right; height: 100%; }
.viewport {
  grid-area: map;
  position: relative;
  overflow: hidden;
  height: min(62vh, 540px);
  min-height: 300px;
  background: #2b3a1c;
  border: 3px solid #6b4a2b;
  border-radius: 6px;
  box-shadow: inset 0 0 0 1px rgba(255, 240, 200, .25);
  cursor: grab;
  touch-action: none;
  user-select: none;
  -webkit-user-select: none;
  -webkit-tap-highlight-color: transparent;
  outline: none;
  contain: strict;
}
.viewport:focus-visible { box-shadow: 0 0 0 3px var(--accent); }
.viewport.dragging { cursor: grabbing; }
.layer {
  position: absolute;
  left: 0;
  top: 0;
  will-change: transform;
  backface-visibility: hidden;
  background-color: #62902f;
  background-repeat: repeat;
  /* the world's edge */
  box-shadow: 0 0 0 4px rgba(20, 28, 10, .6), 0 0 30px 10px rgba(0, 0, 0, .45);
}
/* Soft darker corners over the map, like an old painting. */
.viewport::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: radial-gradient(ellipse at center, transparent 60%, rgba(20, 16, 6, .28) 100%);
}
.tile {
  position: absolute;
  left: 0;
  top: 0;
  width: var(--tile);
  height: var(--tile);
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.tile.current::before {
  content: '';
  position: absolute;
  inset: 8% 0 -4%;
  border-radius: 50%;
  background: radial-gradient(closest-side, rgba(255, 250, 220, .55), rgba(255, 250, 220, 0));
}
.tile.picked::before {
  content: '';
  position: absolute;
  inset: 12% -2% -2%;
  border-radius: 50%;
  border: 2px solid #fff6d0;
  box-shadow: 0 0 8px rgba(255, 246, 208, .8);
}
.tile.picked-empty { border-radius: 50%; box-shadow: inset 0 0 0 2px rgba(255, 255, 255, .7); }
.tile :deep(img) { position: relative; flex: none; pointer-events: none; -webkit-user-drag: none; }
/* Unowned villages look weathered. */
.tile.abandoned :deep(img) { filter: saturate(.25) brightness(.92); }
.bonus-star { position: absolute; top: -2px; right: 0; color: #ffd75a; font-size: 1.05rem; line-height: 1; text-shadow: 0 0 2px #000, 0 0 2px #000; pointer-events: none; }
.bonus-line { color: #7a5200; font-weight: 700; }
.rel { font-weight: 700; text-shadow: 0 0 1px #000; }
/* A small banner on a pole in the owner's colour (see the legend). */
.flag {
  position: absolute;
  top: 10%;
  left: 12%;
  width: 2px;
  height: 18px;
  z-index: 1;
  background: #3a2614;
  border-radius: 1px;
}
.flag::after {
  content: '';
  position: absolute;
  left: 2px;
  top: 0;
  width: 12px;
  height: 9px;
  background: var(--flag);
  clip-path: polygon(0 0, 100% 15%, 72% 50%, 100% 85%, 0 100%);
  filter: drop-shadow(0 0 1px rgba(0, 0, 0, .9));
}
.coords-tag {
  position: absolute;
  bottom: calc(100% + 2px);
  white-space: nowrap;
  font-size: .75rem;
  padding: .05rem .35rem;
  border-radius: 3px;
  background: rgba(30, 22, 12, .85);
  color: #f6e7c1;
}

/* Ring of actions around a clicked village */
.ring { position: absolute; left: 0; top: 0; width: 0; height: 0; z-index: 5; }
.ring-name {
  position: absolute;
  left: 0;
  top: calc(var(--tile) * 1.55);
  transform: translateX(-50%);
  white-space: nowrap;
  font-size: .8rem;
  font-weight: 600;
  padding: .1rem .45rem;
  border-radius: 4px;
  background: rgba(30, 22, 12, .88);
  color: #f6e7c1;
  pointer-events: none;
}
.ring-btn {
  position: absolute;
  left: -19px;
  top: -19px;
  width: 38px;
  height: 38px;
  padding: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: linear-gradient(#5a4128, #3a2a19);
  border: 2px solid #c9a35a;
  box-shadow: 0 2px 4px rgba(0, 0, 0, .5);
  cursor: pointer;
  animation: pop .14s ease-out both;
}
.ring-btn:hover, .ring-btn:focus-visible { z-index: 2; }
.ring-btn:hover, .ring-btn:focus-visible, .ring-btn.active { border-color: #fff3c4; background: linear-gradient(#6d5032, #4a3520); }
.ring-btn.attack { background: linear-gradient(#7a2b1c, #4f1a10); }
.ring-btn.trade { background: linear-gradient(#8a6a2c, #5b4418); }
.ring-tip {
  position: absolute;
  left: calc(100% + 6px);
  top: 50%;
  transform: translateY(-50%);
  white-space: nowrap;
  font-size: .8rem;
  padding: .15rem .45rem;
  border-radius: 4px;
  background: #fff3c4;
  color: #3a2a19;
  border: 1px solid #c9a35a;
  opacity: 0;
  pointer-events: none;
  transition: opacity .1s;
}
.ring-btn:hover .ring-tip, .ring-btn:focus-visible .ring-tip { opacity: 1; }
@media (hover: none) {
  .ring-tip { display: none; }
}
@keyframes pop {
  from { opacity: 0; scale: .6; }
  to { opacity: 1; scale: 1; }
}
.info-card {
  position: absolute;
  left: calc(var(--tile) * 1.5);
  top: calc(var(--tile) * -0.9);
  display: grid;
  gap: .1rem;
  min-width: 11rem;
  max-width: 15rem;
  padding: .5rem .65rem;
  font-size: .85rem;
  border-radius: 6px;
  background: var(--panel);
  color: var(--ink);
  border: 2px solid #c9a35a;
  box-shadow: 0 4px 10px rgba(0, 0, 0, .35);
}
.info-card.flip { left: auto; right: calc(var(--tile) * 1.5); }

.axis { position: absolute; pointer-events: none; color: #fff8e4; font-size: .72rem; font-weight: 600; text-shadow: 0 0 2px #000, 0 0 3px #000; z-index: 6; }
.axis-y { left: 0; top: 0; bottom: 1.2rem; overflow: hidden; width: 1.9rem; background: linear-gradient(to right, rgba(30, 22, 10, .45), transparent); }
.axis-y span { position: absolute; left: 3px; top: 0; display: flex; align-items: center; }
.axis-x { left: 0; right: 0; bottom: 0; height: 1.2rem; background: linear-gradient(to top, rgba(30, 22, 10, .45), transparent); }
.axis-x span { position: absolute; left: 0; bottom: 2px; text-align: center; }
.hint { font-size: .85rem; margin: .35rem 0; text-align: center; }
.legend-star { color: #ffd75a; text-shadow: 0 0 2px #000; }
.legend { display: flex; flex-wrap: wrap; gap: .4rem 1rem; list-style: none; padding: .5rem .75rem; margin: .5rem 0; background: var(--panel); border: 1px solid var(--line); border-radius: 6px; font-size: .9rem; }
.swatch { display: inline-block; width: .9rem; height: .9rem; border: 1px solid rgba(0, 0, 0, .5); border-radius: 2px; vertical-align: middle; }
.side-col { display: grid; gap: .5rem; align-content: start; }
.bar { margin: .5rem 0 0; padding: .25rem .5rem; background: var(--head); border-bottom: 1px solid var(--line); font-size: 1rem; }
.jump { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
.jump input { width: 4.5rem; }
.home { justify-self: start; }
</style>
