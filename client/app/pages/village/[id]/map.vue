<script setup lang="ts">
import {
  BLOCK, MAP_COLOURS, blockKey, blocksFor, clampCoord, continent, distance, tileWidthFor, MAP_TILE_RATIO,
  type MapVillage, type VillageKind,
} from '~/utils/map'
import { MapRenderer } from '~/utils/mapCanvas'

interface MapView {
  worldId: number
  mapSize: number
  x: number
  y: number
  radius: number
  villages: MapVillage[]
}

const route = useRoute()
const { t, n } = useI18n()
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

// The map is painted on a canvas by MapRenderer, which owns the exact camera (the tile at the centre,
// fractional while dragging) and repaints at most once per frame. `cam` is a copy for the rest of the screen
// (heading, minimap, loading), refreshed a few times per second while moving, so dragging never re-renders Vue.
// The camera is kept per village while the game is open and never goes into the URL: changing the URL would
// rebuild the whole screen.
const saved = useState<{ x: number; y: number } | null>(`map-cam-${route.params.id}`, () => null)
const cam = reactive({ x: 250, y: 250 })
const viewport = ref<HTMLElement | null>(null)
const canvas = ref<HTMLCanvasElement | null>(null)
const ringLayer = ref<HTMLElement | null>(null)
const vw = ref(600)
const vh = ref(450)
const tileW = ref(56)
const tileH = computed(() => Math.round(tileW.value / MAP_TILE_RATIO))
let renderer: MapRenderer | null = null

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
    if (renderer) {
      renderer.mapSize = view.mapSize
      renderer.setVillages(next, { x1: view.x - view.radius, y1: view.y - view.radius, x2: view.x + view.radius, y2: view.y + view.radius })
    }
  } catch (e) {
    error.value = e
  } finally {
    loading.delete(key)
  }
}

// ---- What is visible ----
const tilesWide = computed(() => vw.value / tileW.value)
const tilesHigh = computed(() => vh.value / tileH.value)
// A string, so loading only reacts when the visible range of whole tiles changes.
const rangeKey = computed(() => {
  const x1 = Math.max(0, Math.floor(cam.x + 0.5 - tilesWide.value / 2) - 1)
  const y1 = Math.max(0, Math.floor(cam.y + 0.5 - tilesHigh.value / 2) - 1)
  const x2 = Math.min(mapSize.value - 1, Math.ceil(cam.x + 0.5 + tilesWide.value / 2))
  const y2 = Math.min(mapSize.value - 1, Math.ceil(cam.y + 0.5 + tilesHigh.value / 2))
  return `${x1}:${y1}:${x2}:${y2}`
})

// Load what is in view, plus half a block around it, so dragging rarely shows villages popping in.
let loadTimer: ReturnType<typeof setTimeout> | undefined
watch(rangeKey, (key) => {
  clearTimeout(loadTimer)
  loadTimer = setTimeout(() => {
    const [x1, y1, x2, y2] = key.split(':').map(Number) as [number, number, number, number]
    const pad = BLOCK / 2
    for (const b of blocksFor(Math.max(0, x1 - pad), Math.max(0, y1 - pad), x2 + pad, y2 + pad)) loadBlock(b.bx, b.by)
  }, 60)
}, { immediate: true })

// ---- Camera ----
const camera = { x: 250, y: 250 }
let syncTimer: ReturnType<typeof setTimeout> | undefined
let lastSync = 0

function syncCam() {
  clearTimeout(syncTimer)
  syncTimer = undefined
  lastSync = performance.now()
  cam.x = camera.x
  cam.y = camera.y
  saved.value = { x: camera.x, y: camera.y }
}

function setCam(x: number, y: number) {
  camera.x = Math.min(mapSize.value - 1, Math.max(0, x))
  camera.y = Math.min(mapSize.value - 1, Math.max(0, y))
  if (renderer) {
    renderer.camX = camera.x
    renderer.camY = camera.y
    renderer.request()
  }
  // The rest of the screen follows about 6 times a second.
  if (performance.now() - lastSync > 160) syncCam()
  else if (!syncTimer) syncTimer = setTimeout(syncCam, 160)
}

let anim = 0
// Glide to a tile instead of jumping, so the player keeps their bearings.
function glideTo(x: number, y: number, ms = 220) {
  cancelAnimationFrame(anim)
  const sx = camera.x
  const sy = camera.y
  const tx = clampCoord(x, mapSize.value)
  const ty = clampCoord(y, mapSize.value)
  const start = performance.now()
  const step = (now: number) => {
    const p = Math.min(1, (now - start) / ms)
    const e = 1 - (1 - p) ** 3
    setCam(sx + (tx - sx) * e, sy + (ty - sy) * e)
    if (p < 1) anim = requestAnimationFrame(step)
    else syncCam()
  }
  anim = requestAnimationFrame(step)
}

function centreOn(x: number, y: number) {
  cancelAnimationFrame(anim)
  setCam(clampCoord(x, mapSize.value), clampCoord(y, mapSize.value))
}

function pan(dx: number, dy: number) {
  glideTo(camera.x + dx * Math.max(1, Math.floor(tilesWide.value / 2)), camera.y + dy * Math.max(1, Math.floor(tilesHigh.value / 2)))
}

function jump() {
  if (jumpX.value == null || jumpY.value == null) return
  glideTo(jumpX.value, jumpY.value, 300)
}

// Hold the left mouse button (or a finger) and drag. The map follows the pointer exactly, frame by frame.
// A press that barely moves is a click.
let drag: { id: number; sx: number; sy: number; cx: number; cy: number; moved: boolean } | null = null
const dragging = ref(false)

function local(e: PointerEvent) {
  const rect = viewport.value!.getBoundingClientRect()
  return { px: e.clientX - rect.left, py: e.clientY - rect.top }
}

function onDown(e: PointerEvent) {
  if (e.pointerType === 'mouse' && e.button !== 0) return
  cancelAnimationFrame(anim)
  drag = { id: e.pointerId, sx: e.clientX, sy: e.clientY, cx: camera.x, cy: camera.y, moved: false }
}

function onMove(e: PointerEvent) {
  if (!drag) {
    if (e.pointerType === 'mouse') hoverAt(e)
    return
  }
  if (e.pointerId !== drag.id) return
  if (!drag.moved) {
    if (Math.hypot(e.clientX - drag.sx, e.clientY - drag.sy) < 5) return
    // Start from where the pointer is now, so the map does not jump by the dead zone.
    drag.moved = true
    drag.sx = e.clientX
    drag.sy = e.clientY
    dragging.value = true
    viewport.value?.setPointerCapture(e.pointerId)
    setHover(null)
  }
  setCam(drag.cx - (e.clientX - drag.sx) / tileW.value, drag.cy - (e.clientY - drag.sy) / tileH.value)
}

function onUp(e: PointerEvent) {
  if (!drag || e.pointerId !== drag.id) return
  const wasClick = !drag.moved
  drag = null
  dragging.value = false
  syncCam()
  if (wasClick) clickAt(e)
}

function onCancel() {
  drag = null
  dragging.value = false
  syncCam()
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
  glideTo(Math.round(camera.x) + m[0], Math.round(camera.y) + m[1], 120)
}

// Only villages react to the pointer: the cursor, a light ring and a card with its owner and points show
// which one is under it. The card only changes when the pointer moves to another village.
let hovered = ''
const hoverCard = shallowRef<{ v: MapVillage; left: boolean; up: boolean } | null>(null)
function setHover(v: MapVillage | null) {
  const key = v ? `${v.x}:${v.y}` : ''
  if (key === hovered) return
  hovered = key
  if (renderer) {
    renderer.hover = v ? { x: v.x, y: v.y } : null
    renderer.request()
  }
  if (viewport.value) viewport.value.style.cursor = v ? 'pointer' : ''
  if (!v || !renderer) {
    hoverCard.value = null
    return
  }
  // Keep the card inside the map: open it to the left near the right edge, above the village near the bottom.
  const { ox, oy } = renderer.offset()
  const sx = ox + (v.x + 0.5) * tileW.value
  const sy = oy + (v.y + 1) * tileH.value
  hoverCard.value = { v, left: sx > vw.value - 170, up: sy > vh.value - 130 }
}

function villageAt(e: PointerEvent) {
  const { px, py } = local(e)
  const tile = renderer?.tileAt(px, py)
  return tile ? villages.value.get(`${tile.x}:${tile.y}`) ?? null : null
}

function hoverAt(e: PointerEvent) {
  setHover(villageAt(e))
}

// ---- Clicking a village opens a ring of actions around it; empty land does nothing ----
const menu = ref<{ x: number; y: number } | null>(null)
const infoOpen = ref(false)
const menuVillage = computed(() => (menu.value ? villages.value.get(`${menu.value.x}:${menu.value.y}`) ?? null : null))

watch(menu, (m) => {
  if (!renderer) return
  renderer.selected = m
  renderer.request()
})

function clickAt(e: PointerEvent) {
  const v = villageAt(e)
  if (!v) {
    closeMenu()
    return
  }
  const same = menu.value?.x === v.x && menu.value?.y === v.y
  menu.value = same ? null : { x: v.x, y: v.y }
  infoOpen.value = false
  // Bring a village near the edge into view so its ring fits.
  const { px, py } = local(e)
  const margin = tileW.value * 1.6
  if (!same && (px < margin || py < margin || px > vw.value - margin || py > vh.value - margin)) glideTo(v.x, v.y)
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
  const r = Math.max(46, tileW.value * 0.95)
  const start = n <= 2 ? -Math.PI / 2 - 0.5 : -Math.PI * 0.75
  const spread = n <= 1 ? 0 : Math.min(Math.PI * 1.5, (Math.PI * 2 * (n - 1)) / n)
  const a = start + (n <= 1 ? 0 : (spread * i) / (n - 1))
  return { transform: `translate(${Math.round(Math.cos(a) * r)}px, ${Math.round(Math.sin(a) * r)}px)` }
}

// ---- Size and painting ----
let observer: ResizeObserver | null = null
function measure() {
  const el = viewport.value
  if (!el || !renderer) return
  vw.value = el.clientWidth
  vh.value = el.clientHeight
  tileW.value = tileWidthFor(el.clientWidth)
  // At most 2 device pixels per CSS pixel: sharp on phones, and the painted chunks stay small in memory.
  const dpr = Math.min(2, window.devicePixelRatio || 1)
  renderer.setSize(vw.value, vh.value, dpr, tileW.value)
}

function startAt() {
  const q = route.query
  if (q.x != null && q.y != null) return { x: Number(q.x), y: Number(q.y) }
  if (saved.value) return saved.value
  if (home.value) return { x: home.value.x, y: home.value.y }
  return { x: mapSize.value / 2, y: mapSize.value / 2 }
}

const start = startAt()
camera.x = cam.x = clampCoord(start.x, mapSize.value)
camera.y = cam.y = clampCoord(start.y, mapSize.value)

// When the skin's manifest arrives (or the skin changes) the picture files change: paint again.
watch(() => icon('map.ground'), () => renderer?.reset())
watch(fromVillage, (id) => {
  if (!renderer) return
  renderer.currentId = id
  renderer.setVillages(villages.value)
})

onMounted(() => {
  renderer = new MapRenderer(canvas.value!, icon)
  renderer.mapSize = mapSize.value
  renderer.currentId = fromVillage.value
  renderer.camX = camera.x
  renderer.camY = camera.y
  renderer.setVillages(villages.value)
  // The ring of actions lives in a layer that moves with the map, without Vue in between.
  renderer.onFrame = (ox, oy) => {
    if (ringLayer.value) ringLayer.value.style.transform = `translate3d(${ox}px, ${oy}px, 0)`
  }
  measure()
  observer = new ResizeObserver(measure)
  if (viewport.value) observer.observe(viewport.value)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  clearTimeout(loadTimer)
  clearTimeout(syncTimer)
  cancelAnimationFrame(anim)
  renderer?.destroy()
  renderer = null
})

const showHover = computed(() => {
  const h = hoverCard.value
  return h && !dragging.value && !(menu.value && menu.value.x === h.v.x && menu.value.y === h.v.y) ? h : null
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
            @pointerleave="setHover(null)"
            @keydown="onKey"
            @dragstart.prevent
          >
            <canvas ref="canvas" class="map-canvas" />
            <div ref="ringLayer" class="ring-layer" :style="{ '--tw': `${tileW}px`, '--th': `${tileH}px` }">
              <div
                v-if="showHover"
                class="hover-card"
                :class="{ left: showHover.left, up: showHover.up }"
                :style="{ transform: `translate(${(showHover.v.x + 0.5) * tileW}px, ${(showHover.up ? showHover.v.y : showHover.v.y + 1) * tileH}px)` }"
                aria-hidden="true"
              >
                <div class="hover-inner">
                  <div class="hover-head">
                    {{ displayName(showHover.v.name, showHover.v.bonus) }} {{ t('village.coords', { x: showHover.v.x, y: showHover.v.y }) }}
                    {{ t('map.hover.continent', { n: continent(showHover.v.x, showHover.v.y) }) }}
                  </div>
                  <dl>
                    <dt>{{ t('map.hover.points') }}</dt>
                    <dd>{{ n(showHover.v.points) }}</dd>
                    <dt>{{ t('map.hover.owner') }}</dt>
                    <dd v-if="showHover.v.playerName">
                      <strong>{{ showHover.v.playerName }}</strong>
                      <template v-if="showHover.v.playerPoints != null">
                        ({{ t('map.hover.ownerTotals', { points: n(showHover.v.playerPoints), villages: n(showHover.v.playerVillages ?? 1) }) }})
                      </template>
                    </dd>
                    <dd v-else>{{ t('map.hover.barbarian') }}</dd>
                    <template v-if="showHover.v.tribeTag">
                      <dt>{{ t('map.hover.tribe') }}</dt>
                      <dd>
                        <strong>{{ showHover.v.tribeName ?? showHover.v.tribeTag }}</strong> [{{ showHover.v.tribeTag }}]
                        <template v-if="showHover.v.tribePoints != null">({{ t('map.hover.tribeTotals', { points: n(showHover.v.tribePoints) }) }})</template>
                      </dd>
                    </template>
                  </dl>
                  <p v-if="showHover.v.bonus" class="bonus-line">★ {{ bonusText(showHover.v.bonus) }}</p>
                  <p v-if="showHover.v.protectedPlayer" class="hover-note">🛡 {{ t('map.protected') }}</p>
                </div>
              </div>
              <div
                v-if="menu && menuVillage"
                class="ring"
                :style="{ transform: `translate(${(menu.x + 0.5) * tileW}px, ${(menu.y + 0.5) * tileH}px)` }"
                @pointerdown.stop
                @pointermove.stop
                @pointerup.stop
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
  border: 1px solid var(--line-strong);
  border-radius: var(--radius);
  padding: .15rem;
}
.pan { padding: 0; min-height: 1.4rem; background: transparent; color: var(--muted); border: none; font-size: .85rem; }
.pan:hover { color: var(--ink); }
.up { grid-area: up; }
.down { grid-area: down; }
.left { grid-area: left; height: 100%; }
.right { grid-area: right; height: 100%; }
/* On phones the finger moves the map; the arrows would only take width from it. */
@media (max-width: 600px) {
  .frame { grid-template-columns: minmax(0, 1fr); grid-template-areas: "map"; padding: 0; border: none; background: none; }
  .pan { display: none; }
}
.viewport {
  grid-area: map;
  position: relative;
  overflow: hidden;
  height: min(62vh, 540px);
  min-height: 300px;
  background: #2b3a1c;
  border: 2px solid var(--frame);
  border-radius: 2px;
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
.map-canvas { position: absolute; inset: 0; width: 100%; height: 100%; display: block; }
/* Soft darker corners over the map, like an old painting. */
.viewport::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  background: radial-gradient(ellipse at center, transparent 65%, rgba(20, 16, 6, .22) 100%);
}
.ring-layer { position: absolute; left: 0; top: 0; width: 0; height: 0; will-change: transform; z-index: 2; }
.bonus-line { color: #7a5200; font-weight: 700; }
/* Card under a hovered village: name, coordinates, points, owner and tribe. */
.hover-card { position: absolute; left: 0; top: 0; width: 0; height: 0; z-index: 4; pointer-events: none; }
.hover-inner {
  position: absolute;
  left: -40px;
  top: 4px;
  font-size: .82rem;
  line-height: 1.35;
  color: var(--ink);
  background: var(--panel);
  border: 1px solid #b89a5e;
  border-radius: 6px;
  box-shadow: 0 6px 16px rgba(0, 0, 0, .35);
  overflow: hidden;
}
.hover-card.left .hover-inner { left: auto; right: -40px; }
.hover-card.up .hover-inner { top: auto; bottom: 4px; }
.hover-head { padding: .3rem .6rem; font-weight: 700; background: var(--head); border-bottom: 1px solid var(--line); white-space: nowrap; }
.hover-inner dl { display: grid; grid-template-columns: auto 1fr; gap: .15rem .7rem; margin: 0; padding: .4rem .6rem; }
.hover-inner dt { color: var(--muted); }
.hover-inner dd { margin: 0; white-space: nowrap; }
.hover-inner p { margin: 0; padding: 0 .6rem .4rem; }
.hover-note { color: var(--muted); }
.rel { font-weight: 700; text-shadow: 0 0 1px #000; }

/* Ring of actions around a clicked village */
.ring { position: absolute; left: 0; top: 0; width: 0; height: 0; z-index: 5; }
.ring-name {
  position: absolute;
  left: 0;
  top: calc(var(--th) * 1.1 + 22px);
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
  left: calc(var(--tw) + 30px);
  top: calc(var(--th) * -1.2);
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
.info-card.flip { left: auto; right: calc(var(--tw) + 30px); }

.hint { font-size: .85rem; margin: .35rem 0; text-align: center; }
.legend-star { color: #ffd75a; text-shadow: 0 0 2px #000; }
.legend { display: flex; flex-wrap: wrap; gap: .4rem 1rem; list-style: none; padding: .5rem .75rem; margin: .5rem 0; background: var(--panel); border: 1px solid var(--line-strong); border-radius: var(--radius); font-size: .85rem; }
.swatch { display: inline-block; width: .9rem; height: .9rem; border: 1px solid rgba(0, 0, 0, .5); border-radius: 2px; vertical-align: middle; }
.side-col { display: grid; gap: .5rem; align-content: start; }
.bar { margin: .5rem 0 0; padding: .2rem .5rem; background: var(--head); border: 1px solid var(--line-strong); font-family: var(--body-font); font-size: .92rem; }
.jump { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
.jump input { width: 4.5rem; }
.home { justify-self: start; }
</style>
