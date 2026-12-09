<script setup lang="ts">
import { buildGrid, clampCoord, distance, type MapTile, type MapVillage } from '~/utils/map'

interface MapView {
  worldId: number
  mapSize: number
  x: number
  y: number
  radius: number
  villages: MapVillage[]
}

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const displayName = useVillageName()
const worldId = computed(() => Number(route.params.worldId))
// Where distances are measured from: the village the player came from.
const from = computed(() => {
  const fx = Number(route.query.fx)
  const fy = Number(route.query.fy)
  return Number.isFinite(fx) && Number.isFinite(fy) && route.query.fx !== undefined ? { x: fx, y: fy } : null
})

// The village the player came from, so attacks and support can be sent from it.
const fromVillage = computed(() => (route.query.fv !== undefined ? Number(route.query.fv) : null))

const view = ref<MapView | null>(null)
const error = ref<unknown>(null)
const selected = ref<MapTile | null>(null)
const jumpX = ref<number | null>(null)
const jumpY = ref<number | null>(null)
// Phones get a 9 x 9 area, wider screens 13 x 13.
const radius = ref(4)

async function load() {
  const size = view.value?.mapSize ?? 500
  const x = clampCoord(Number(route.query.x ?? size / 2), size)
  const y = clampCoord(Number(route.query.y ?? size / 2), size)
  try {
    view.value = await api<MapView>(`/api/worlds/${worldId.value}/map?x=${x}&y=${y}&radius=${radius.value}`)
    error.value = null
    if (selected.value) {
      selected.value = grid.value.flat().find(tile => tile.x === selected.value!.x && tile.y === selected.value!.y) ?? null
    }
  } catch (e) {
    error.value = e
  }
}

function moveTo(x: number, y: number) {
  const size = view.value?.mapSize ?? 500
  router.replace({ query: { ...route.query, x: clampCoord(x, size), y: clampCoord(y, size) } })
}

function pan(dx: number, dy: number) {
  if (!view.value) return
  const step = view.value.radius
  moveTo(view.value.x + dx * step, view.value.y + dy * step)
}

function jump() {
  if (jumpX.value == null || jumpY.value == null) return
  moveTo(jumpX.value, jumpY.value)
}

const grid = computed(() => (view.value
  ? buildGrid(view.value.x, view.value.y, view.value.radius, view.value.mapSize, view.value.villages)
  : []))

function select(tile: MapTile) {
  if (tile.inside) selected.value = tile
}

function tileClass(tile: MapTile) {
  const v = tile.village
  return {
    outside: !tile.inside,
    own: v?.own,
    abandoned: v?.abandoned,
    other: v && !v.own && !v.abandoned,
    origin: from.value && tile.x === from.value.x && tile.y === from.value.y,
    selected: selected.value && selected.value.x === tile.x && selected.value.y === tile.y,
  }
}

function tileLabel(tile: MapTile) {
  const coords = t('village.coords', { x: tile.x, y: tile.y })
  return tile.village ? `${displayName(tile.village.name)} ${coords}` : coords
}

watch(() => [route.query.x, route.query.y], load)
onMounted(() => {
  radius.value = window.innerWidth >= 700 ? 6 : 4
  load()
})
</script>

<template>
  <section class="map-page">
    <header class="map-head">
      <h1>{{ t('map.title') }}</h1>
      <form class="jump" @submit.prevent="jump">
        <input v-model.number="jumpX" type="number" inputmode="numeric" min="0" :placeholder="'x'" :aria-label="'x'" />
        <input v-model.number="jumpY" type="number" inputmode="numeric" min="0" :placeholder="'y'" :aria-label="'y'" />
        <button type="submit">{{ t('map.go') }}</button>
      </form>
    </header>

    <FormErrors :error="error" />

    <div v-if="view" class="map-wrap">
      <div class="map-controls">
        <button type="button" class="pan up" :aria-label="t('map.north')" @click="pan(0, -1)">▲</button>
        <button type="button" class="pan left" :aria-label="t('map.west')" @click="pan(-1, 0)">◀</button>
        <div class="map-grid" :style="{ gridTemplateColumns: `repeat(${view.radius * 2 + 1}, 1fr)` }">
          <template v-for="row in grid" :key="row[0]?.y">
            <button
              v-for="tile in row"
              :key="`${tile.x}:${tile.y}`"
              type="button"
              class="tile"
              :class="tileClass(tile)"
              :disabled="!tile.inside"
              :aria-label="tileLabel(tile)"
              :title="tileLabel(tile)"
              @click="select(tile)"
            >
              <GameIcon v-if="tile.village" name="village.default" :size="28" />
            </button>
          </template>
        </div>
        <button type="button" class="pan right" :aria-label="t('map.east')" @click="pan(1, 0)">▶</button>
        <button type="button" class="pan down" :aria-label="t('map.south')" @click="pan(0, 1)">▼</button>
      </div>
      <p class="muted center">{{ t('map.centre', { x: view.x, y: view.y }) }}</p>

      <ul class="legend muted">
        <li><span class="swatch own" /> {{ t('map.legendOwn') }}</li>
        <li><span class="swatch other" /> {{ t('map.legendOther') }}</li>
        <li><span class="swatch abandoned" /> {{ t('map.legendAbandoned') }}</li>
      </ul>

      <section v-if="selected" class="card tile-info">
        <template v-if="selected.village">
          <h2>{{ displayName(selected.village.name) }} <span class="muted">{{ t('village.coords', { x: selected.x, y: selected.y }) }}</span></h2>
          <p v-if="selected.village.abandoned">{{ t('map.abandoned') }}</p>
          <p v-else>{{ t('map.owner', { name: selected.village.playerName }) }}<template v-if="selected.village.own"> · {{ t('map.yours') }}</template></p>
          <p class="muted">{{ t('map.points', { points: selected.village.points }) }}<template v-if="selected.village.protectedPlayer"> · 🛡 {{ t('map.protected') }}</template></p>
        </template>
        <template v-else>
          <h2>{{ t('map.empty') }} <span class="muted">{{ t('village.coords', { x: selected.x, y: selected.y }) }}</span></h2>
        </template>
        <p v-if="from" class="muted">{{ t('map.distance', { n: distance(from.x, from.y, selected.x, selected.y).toFixed(1) }) }}</p>
        <div class="tile-actions">
          <NuxtLink v-if="selected.village?.own" :to="`/village/${selected.village.id}`" class="button">{{ t('map.openVillage') }}</NuxtLink>
          <template v-if="selected.village && fromVillage && selected.village.id !== fromVillage">
            <NuxtLink v-if="!selected.village.own && !selected.village.protectedPlayer" :to="{ path: `/village/${fromVillage}/send`, query: { x: selected.x, y: selected.y, kind: 'attack' } }" class="button">{{ t('army.kind.attack') }}</NuxtLink>
            <NuxtLink :to="{ path: `/village/${fromVillage}/send`, query: { x: selected.x, y: selected.y, kind: 'support' } }" class="button secondary-link">{{ t('army.kind.support') }}</NuxtLink>
          </template>
        </div>
      </section>
    </div>
  </section>
</template>

<style scoped>
.map-head { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .5rem; }
.map-head h1 { margin: 0; }
.jump { display: flex; gap: .4rem; }
.jump input { width: 4.5rem; }
.map-controls {
  display: grid;
  grid-template-columns: 2rem 1fr 2rem;
  grid-template-areas: ". up ." "left grid right" ". down .";
  gap: .25rem;
  align-items: center;
  margin-top: .75rem;
}
.pan { padding: .25rem; min-height: 2rem; background: var(--panel); color: var(--ink); border: 1px solid var(--line); }
.up { grid-area: up; }
.down { grid-area: down; }
.left { grid-area: left; height: 100%; }
.right { grid-area: right; height: 100%; }
.map-grid { grid-area: grid; display: grid; gap: 1px; background: #8fa86a; border: 2px solid var(--line); border-radius: 6px; overflow: hidden; }
.tile { aspect-ratio: 1; padding: 0; border: none; border-radius: 0; background: #a9c17e; display: flex; align-items: center; justify-content: center; min-width: 0; cursor: pointer; }
.tile:nth-child(3n) { background: #a3bb77; }
.tile.outside { background: #4d4436; cursor: default; }
.tile.own { background: #e6c35c; }
.tile.other { background: #c9785a; }
.tile.abandoned { background: #b5ad9c; }
.tile.origin { outline: 3px solid var(--accent); outline-offset: -3px; }
.tile.selected { outline: 3px solid var(--ink); outline-offset: -3px; }
.tile :deep(img) { width: 70%; height: auto; }
.center { text-align: center; margin: .5rem 0; }
.legend { display: flex; flex-wrap: wrap; gap: .5rem 1rem; list-style: none; padding: 0; justify-content: center; font-size: .9rem; }
.swatch { display: inline-block; width: .9rem; height: .9rem; border-radius: 3px; vertical-align: middle; }
.swatch.own { background: #e6c35c; }
.swatch.other { background: #c9785a; }
.swatch.abandoned { background: #b5ad9c; }
.tile-info h2 { margin-top: 0; }
.tile-actions { display: flex; gap: .5rem; flex-wrap: wrap; }
</style>
