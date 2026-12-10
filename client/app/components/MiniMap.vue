<script setup lang="ts">
import { MAP_COLOURS, MINIMAP_KINDS, clampCoord } from '~/utils/map'

// Overview of a large area around the main map: villages as coloured dots and a frame showing what the main
// map shows. Click or drag on it to move the main map there.
const props = defineProps<{
  worldId: number
  mapSize: number
  // Centre of the main map and how many tiles it shows.
  centre: { x: number; y: number }
  viewWidth: number
  viewHeight: number
  current: { x: number; y: number } | null
}>()
const emit = defineEmits<{ move: [x: number, y: number] }>()

interface MiniMapView { mapSize: number; x: number; y: number; radius: number; villages: [number, number, number][] }

const RADIUS = 50
const SIDE = RADIUS * 2 + 1
const PX = 3

const canvas = ref<HTMLCanvasElement | null>(null)
const data = ref<MiniMapView | null>(null)
const error = ref<unknown>(null)
let loadingFor = ''

async function load(x: number, y: number) {
  const key = `${x}:${y}`
  if (loadingFor === key) return
  loadingFor = key
  try {
    data.value = await api<MiniMapView>(`/api/worlds/${props.worldId}/minimap?x=${x}&y=${y}&radius=${RADIUS}`)
    error.value = null
  } catch (e) {
    error.value = e
  } finally {
    loadingFor = ''
  }
}

// Reload around the main map once it gets close to the minimap's edge.
watch(() => [Math.round(props.centre.x), Math.round(props.centre.y)] as const, ([x, y]) => {
  const d = data.value
  if (!d || Math.abs(x - d.x) > RADIUS / 2 || Math.abs(y - d.y) > RADIUS / 2) load(x, y)
}, { immediate: true })

function draw() {
  const c = canvas.value
  const d = data.value
  if (!c || !d) return
  const ctx = c.getContext('2d')
  if (!ctx) return
  const x0 = d.x - RADIUS
  const y0 = d.y - RADIUS
  ctx.fillStyle = '#3b3326'
  ctx.fillRect(0, 0, c.width, c.height)
  // The world itself, then lines every 10 tiles.
  const wx1 = Math.max(0, -x0) * PX
  const wy1 = Math.max(0, -y0) * PX
  const wx2 = Math.min(SIDE, props.mapSize - x0) * PX
  const wy2 = Math.min(SIDE, props.mapSize - y0) * PX
  ctx.fillStyle = '#5d8a2f'
  ctx.fillRect(wx1, wy1, wx2 - wx1, wy2 - wy1)
  ctx.fillStyle = 'rgba(0,0,0,.18)'
  for (let i = 0; i < SIDE; i++) {
    if ((x0 + i) % 10 === 0) ctx.fillRect(i * PX, wy1, 1, wy2 - wy1)
    if ((y0 + i) % 10 === 0) ctx.fillRect(wx1, i * PX, wx2 - wx1, 1)
  }
  ctx.fillStyle = 'rgba(0,0,0,.6)'
  for (let i = 0; i < SIDE; i++) {
    if ((x0 + i) % 100 === 0) ctx.fillRect(i * PX, wy1, 2, wy2 - wy1)
    if ((y0 + i) % 100 === 0) ctx.fillRect(wx1, i * PX, wx2 - wx1, 2)
  }
  for (const [x, y, kind] of d.villages) {
    const isCurrent = props.current && props.current.x === x && props.current.y === y
    ctx.fillStyle = MAP_COLOURS[isCurrent ? 'current' : MINIMAP_KINDS[kind] ?? 'other']
    ctx.fillRect((x - x0) * PX, (y - y0) * PX, PX, PX)
  }
  // Frame of what the main map shows.
  ctx.strokeStyle = '#fff'
  ctx.lineWidth = 1
  const fx = (props.centre.x + 0.5 - props.viewWidth / 2 - x0) * PX
  const fy = (props.centre.y + 0.5 - props.viewHeight / 2 - y0) * PX
  ctx.strokeRect(Math.round(fx) + 0.5, Math.round(fy) + 0.5, Math.round(props.viewWidth * PX), Math.round(props.viewHeight * PX))
}

watch([data, () => props.centre.x, () => props.centre.y, () => props.viewWidth, () => props.viewHeight, () => props.current], draw)
onMounted(draw)

let dragging = false
function moveToPointer(e: PointerEvent) {
  const c = canvas.value
  const d = data.value
  if (!c || !d) return
  const rect = c.getBoundingClientRect()
  const tx = ((e.clientX - rect.left) / rect.width) * SIDE
  const ty = ((e.clientY - rect.top) / rect.height) * SIDE
  emit('move', clampCoord(d.x - RADIUS + tx - 0.5, props.mapSize), clampCoord(d.y - RADIUS + ty - 0.5, props.mapSize))
}
function down(e: PointerEvent) {
  if (e.button !== 0) return
  dragging = true
  canvas.value?.setPointerCapture(e.pointerId)
  moveToPointer(e)
}
function move(e: PointerEvent) {
  if (dragging) moveToPointer(e)
}
function up() {
  dragging = false
}
</script>

<template>
  <div class="minimap">
    <canvas
      ref="canvas"
      :width="SIDE * PX"
      :height="SIDE * PX"
      @pointerdown="down"
      @pointermove="move"
      @pointerup="up"
      @pointercancel="up"
    />
    <FormErrors :error="error" />
  </div>
</template>

<style scoped>
.minimap canvas {
  display: block;
  width: 100%;
  max-width: 303px;
  aspect-ratio: 1;
  margin: 0 auto;
  image-rendering: pixelated;
  border: 3px solid #6b4a2b;
  border-radius: 4px;
  cursor: crosshair;
  touch-action: none;
}
</style>
