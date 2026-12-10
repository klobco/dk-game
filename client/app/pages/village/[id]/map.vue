<script setup lang="ts">
import {
  BLOCK, MAP_COLOURS, blockKey, blocksFor, clampCoord, distance, scenery, villageKind,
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

interface Selected { x: number; y: number }

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const displayName = useVillageName()
const { village: home } = useVillageState()
const worldId = computed(() => home.value?.worldId ?? 1)
// Distances are measured from, and attacks sent from, the village the player is in.
const from = computed(() => (home.value ? { x: home.value.x, y: home.value.y } : null))
const fromVillage = computed(() => home.value?.id ?? null)

const mapSize = ref(500)
const error = ref<unknown>(null)
const selected = ref<Selected | null>(null)
const jumpX = ref<number | null>(null)
const jumpY = ref<number | null>(null)

// Camera: the tile at the centre of the map, as a fraction while dragging.
const cam = reactive({ x: 250, y: 250 })
const viewport = ref<HTMLElement | null>(null)
const vw = ref(600)
const vh = ref(450)
const tile = ref(48)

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

let loadTimer: ReturnType<typeof setTimeout> | undefined
watch(rangeKey, () => {
  clearTimeout(loadTimer)
  loadTimer = setTimeout(() => {
    const r = range.value
    for (const b of blocksFor(r.x1, r.y1, r.x2, r.y2)) loadBlock(b.bx, b.by)
  }, 120)
}, { immediate: true })

interface Item { x: number; y: number; village: MapVillage | null; kind: VillageKind | null; scenery: 'forest' | 'lake' | null }
const items = computed<Item[]>(() => {
  const r = range.value
  const out: Item[] = []
  for (let y = r.y1; y <= r.y2; y++) {
    for (let x = r.x1; x <= r.x2; x++) {
      const v = villages.value.get(`${x}:${y}`) ?? null
      if (v) out.push({ x, y, village: v, kind: villageKind(v, fromVillage.value), scenery: null })
      else {
        const s = scenery(x, y)
        if (s) out.push({ x, y, village: null, kind: null, scenery: s })
      }
    }
  }
  return out
})

// The world layer is moved under the viewport; tile (x, y) sits at (x * tile, y * tile) inside it.
const offsetX = computed(() => vw.value / 2 - (cam.x + 0.5) * tile.value)
const offsetY = computed(() => vh.value / 2 - (cam.y + 0.5) * tile.value)
const layerStyle = computed(() => ({
  width: `${mapSize.value * tile.value}px`,
  height: `${mapSize.value * tile.value}px`,
  transform: `translate(${offsetX.value}px, ${offsetY.value}px)`,
  '--tile': `${tile.value}px`,
}))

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
function clampCam() {
  cam.x = Math.min(mapSize.value - 1, Math.max(0, cam.x))
  cam.y = Math.min(mapSize.value - 1, Math.max(0, cam.y))
}

function centreOn(x: number, y: number) {
  cam.x = clampCoord(x, mapSize.value)
  cam.y = clampCoord(y, mapSize.value)
  syncUrl()
}

function syncUrl() {
  const x = Math.round(cam.x)
  const y = Math.round(cam.y)
  if (Number(route.query.x) === x && Number(route.query.y) === y) return
  router.replace({ query: { ...route.query, x, y } })
}

function pan(dx: number, dy: number) {
  centreOn(cam.x + dx * Math.max(1, Math.floor(tilesWide.value / 2)), cam.y + dy * Math.max(1, Math.floor(tilesHigh.value / 2)))
}

function jump() {
  if (jumpX.value == null || jumpY.value == null) return
  centreOn(jumpX.value, jumpY.value)
}

// Hold the left mouse button (or a finger) and drag. A press that barely moves is a click on a tile.
let drag: { id: number; sx: number; sy: number; cx: number; cy: number; moved: boolean } | null = null
const dragging = ref(false)

function onDown(e: PointerEvent) {
  if (e.pointerType === 'mouse' && e.button !== 0) return
  drag = { id: e.pointerId, sx: e.clientX, sy: e.clientY, cx: cam.x, cy: cam.y, moved: false }
  viewport.value?.setPointerCapture(e.pointerId)
}

function onMove(e: PointerEvent) {
  if (!drag || e.pointerId !== drag.id) return
  const dx = e.clientX - drag.sx
  const dy = e.clientY - drag.sy
  if (!drag.moved && Math.hypot(dx, dy) < 6) return
  drag.moved = true
  dragging.value = true
  cam.x = drag.cx - dx / tile.value
  cam.y = drag.cy - dy / tile.value
  clampCam()
}

function onUp(e: PointerEvent) {
  if (!drag || e.pointerId !== drag.id) return
  const wasClick = !drag.moved
  drag = null
  dragging.value = false
  if (wasClick) {
    const rect = viewport.value!.getBoundingClientRect()
    const x = Math.floor((e.clientX - rect.left - offsetX.value) / tile.value)
    const y = Math.floor((e.clientY - rect.top - offsetY.value) / tile.value)
    if (x >= 0 && y >= 0 && x < mapSize.value && y < mapSize.value) selected.value = { x, y }
  } else {
    syncUrl()
  }
}

function onKey(e: KeyboardEvent) {
  const moves: Record<string, [number, number]> = { ArrowUp: [0, -1], ArrowDown: [0, 1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] }
  const m = moves[e.key]
  if (!m) return
  e.preventDefault()
  centreOn(cam.x + m[0], cam.y + m[1])
}

// ---- Selected tile ----
const selectedVillage = computed(() => (selected.value ? villages.value.get(`${selected.value.x}:${selected.value.y}`) ?? null : null))

function isSelected(item: Item) {
  return selected.value?.x === item.x && selected.value?.y === item.y
}

function itemLabel(item: Item) {
  const coords = t('village.coords', { x: item.x, y: item.y })
  return item.village ? `${displayName(item.village.name)} ${coords}` : coords
}

// ---- Size ----
let observer: ResizeObserver | null = null
function measure() {
  const el = viewport.value
  if (!el) return
  vw.value = el.clientWidth
  vh.value = el.clientHeight
  tile.value = el.clientWidth < 500 ? 40 : 52
}

function fromQuery() {
  const size = mapSize.value
  const x = route.query.x ?? home.value?.x
  const y = route.query.y ?? home.value?.y
  if (x != null && y != null) {
    cam.x = clampCoord(Number(x), size)
    cam.y = clampCoord(Number(y), size)
  }
}

watch(() => [route.query.x, route.query.y], () => {
  if (Number(route.query.x) !== Math.round(cam.x) || Number(route.query.y) !== Math.round(cam.y)) fromQuery()
})

fromQuery()
onMounted(() => {
  measure()
  observer = new ResizeObserver(measure)
  if (viewport.value) observer.observe(viewport.value)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  clearTimeout(loadTimer)
})

const LEGEND: VillageKind[] = ['current', 'own', 'other', 'abandoned']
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
            @pointercancel="onUp"
            @keydown="onKey"
          >
            <div class="layer" :style="layerStyle">
              <div
                v-for="item in items"
                :key="`${item.x}:${item.y}`"
                class="tile"
                :class="[item.kind, { selected: isSelected(item), scenery: !item.village }]"
                :style="{ left: `${item.x * tile}px`, top: `${item.y * tile}px` }"
                :title="item.village ? itemLabel(item) : undefined"
              >
                <template v-if="item.village">
                  <GameIcon name="village.default" :size="Math.round(tile * 0.72)" />
                  <span class="flag" :style="{ background: MAP_COLOURS[item.kind!] }" />
                </template>
                <GameIcon v-else :name="`map.${item.scenery}`" :size="Math.round(tile * 0.9)" />
              </div>
              <div v-if="selected && !selectedVillage" class="tile selected" :style="{ left: `${selected.x * tile}px`, top: `${selected.y * tile}px` }" />
            </div>
            <div class="axis axis-y" aria-hidden="true">
              <span v-for="y in yLabels" :key="y" :style="{ top: `${offsetY + y * tile}px`, height: `${tile}px` }">{{ y }}</span>
            </div>
            <div class="axis axis-x" aria-hidden="true">
              <span v-for="x in xLabels" :key="x" :style="{ left: `${offsetX + x * tile}px`, width: `${tile}px` }">{{ x }}</span>
            </div>
          </div>
          <button type="button" class="pan right" :aria-label="t('map.east')" @click="pan(1, 0)">▶</button>
          <button type="button" class="pan down" :aria-label="t('map.south')" @click="pan(0, 1)">▼</button>
        </div>
        <p class="muted hint">{{ t('map.dragHint') }}</p>

        <ul class="legend">
          <li v-for="kind in LEGEND" :key="kind"><span class="swatch" :style="{ background: MAP_COLOURS[kind] }" /> {{ t(`map.legend.${kind}`) }}</li>
        </ul>

        <section v-if="selected" class="tile-info">
          <template v-if="selectedVillage">
            <h2>{{ displayName(selectedVillage.name) }} <span class="muted">{{ t('village.coords', { x: selected.x, y: selected.y }) }}</span></h2>
            <p v-if="selectedVillage.abandoned">{{ t('map.abandoned') }}</p>
            <p v-else>{{ t('map.owner', { name: selectedVillage.playerName }) }}<template v-if="selectedVillage.own"> · {{ t('map.yours') }}</template></p>
            <p class="muted">{{ t('map.points', { points: selectedVillage.points }) }}<template v-if="selectedVillage.protectedPlayer"> · 🛡 {{ t('map.protected') }}</template></p>
          </template>
          <h2 v-else>{{ t('map.empty') }} <span class="muted">{{ t('village.coords', { x: selected.x, y: selected.y }) }}</span></h2>
          <p v-if="from" class="muted">{{ t('map.distance', { n: distance(from.x, from.y, selected.x, selected.y).toFixed(1) }) }}</p>
          <div class="tile-actions">
            <NuxtLink v-if="selectedVillage?.own" :to="`/village/${selectedVillage.id}`" class="button">{{ t('map.openVillage') }}</NuxtLink>
            <template v-if="selectedVillage && fromVillage && selectedVillage.id !== fromVillage">
              <NuxtLink v-if="!selectedVillage.own && !selectedVillage.protectedPlayer" :to="{ path: `/village/${fromVillage}/send`, query: { x: selected.x, y: selected.y, kind: 'attack' } }" class="button">{{ t('army.kind.attack') }}</NuxtLink>
              <NuxtLink :to="{ path: `/village/${fromVillage}/send`, query: { x: selected.x, y: selected.y, kind: 'support' } }" class="button secondary-link">{{ t('army.kind.support') }}</NuxtLink>
            </template>
          </div>
        </section>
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
        <button v-if="from" type="button" class="secondary home" @click="centreOn(from.x, from.y)">{{ t('map.backHome') }}</button>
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
  grid-template-columns: 1.6rem minmax(0, 1fr) 1.6rem;
  grid-template-areas: ". up ." "left map right" ". down .";
  gap: .2rem;
  align-items: center;
  background: var(--panel);
  border: 1px solid var(--line);
  border-radius: 6px;
  padding: .2rem;
}
.pan { padding: 0; min-height: 1.6rem; background: transparent; color: var(--muted); border: none; font-size: .9rem; }
.pan:hover { color: var(--ink); }
.up { grid-area: up; }
.down { grid-area: down; }
.left { grid-area: left; height: 100%; }
.right { grid-area: right; height: 100%; }
.viewport {
  grid-area: map;
  position: relative;
  overflow: hidden;
  height: min(62vh, 520px);
  min-height: 300px;
  background: #3b3326;
  border: 3px solid #6b4a2b;
  border-radius: 4px;
  cursor: grab;
  touch-action: none;
  user-select: none;
  outline: none;
}
.viewport:focus-visible { box-shadow: 0 0 0 3px var(--accent); }
.viewport.dragging { cursor: grabbing; }
.layer {
  position: absolute;
  left: 0;
  top: 0;
  will-change: transform;
  background-color: #5d8a2f;
  background-image:
    linear-gradient(to right, rgba(0, 0, 0, .35) 2px, transparent 2px),
    linear-gradient(to bottom, rgba(0, 0, 0, .35) 2px, transparent 2px),
    linear-gradient(to right, rgba(0, 0, 0, .08) 1px, transparent 1px),
    linear-gradient(to bottom, rgba(0, 0, 0, .08) 1px, transparent 1px);
  background-size: calc(var(--tile) * 10) calc(var(--tile) * 10), calc(var(--tile) * 10) calc(var(--tile) * 10), var(--tile) var(--tile), var(--tile) var(--tile);
}
.tile {
  position: absolute;
  width: var(--tile);
  height: var(--tile);
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}
.tile.scenery { opacity: .9; }
.tile.selected { outline: 2px solid #fff; outline-offset: -2px; background: rgba(255, 255, 255, .15); }
.tile.current { background: radial-gradient(circle, rgba(255, 255, 255, .35) 40%, transparent 70%); }
.tile :deep(img) { pointer-events: none; -webkit-user-drag: none; }
.flag {
  position: absolute;
  top: 4px;
  left: 4px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 1px solid rgba(0, 0, 0, .7);
}
.axis { position: absolute; pointer-events: none; color: #fff; font-size: .75rem; text-shadow: 0 0 2px #000, 0 0 2px #000; }
.axis-y { left: 0; top: 0; bottom: 0; width: 2rem; }
.axis-y span { position: absolute; left: 3px; display: flex; align-items: center; }
.axis-x { left: 0; right: 0; bottom: 0; height: 1.2rem; }
.axis-x span { position: absolute; bottom: 2px; text-align: center; }
.hint { font-size: .85rem; margin: .35rem 0; text-align: center; }
.legend { display: flex; flex-wrap: wrap; gap: .4rem 1rem; list-style: none; padding: .5rem .75rem; margin: .5rem 0; background: var(--panel); border: 1px solid var(--line); border-radius: 6px; font-size: .9rem; }
.swatch { display: inline-block; width: .9rem; height: .9rem; border: 1px solid rgba(0, 0, 0, .5); vertical-align: middle; }
.tile-info { background: var(--panel); border: 1px solid var(--line); border-radius: 6px; padding: .75rem; }
.tile-info h2 { margin-top: 0; font-size: 1.15rem; }
.tile-actions { display: flex; gap: .5rem; flex-wrap: wrap; }
.side-col { display: grid; gap: .5rem; align-content: start; }
.bar { margin: .5rem 0 0; padding: .25rem .5rem; background: var(--panel); border-bottom: 2px solid var(--line); font-size: 1rem; }
.jump { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; }
.jump input { width: 4.5rem; }
.home { justify-self: start; }
</style>
