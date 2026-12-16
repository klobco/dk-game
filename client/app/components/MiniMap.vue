<script setup lang="ts">
import { MAP_COLOURS, MINIMAP_KINDS, clampCoord } from '~/utils/map'

// Overview of a large area: villages as coloured dots and, next to the main map, a frame showing what the
// main map shows. Click or drag on it to move there. `highlight` marks villages (for example one player's).
const props = defineProps<{
  worldId: number
  mapSize: number
  centre: { x: number; y: number }
  // How many tiles the main map shows; no frame without them.
  viewWidth?: number
  viewHeight?: number
  current: { x: number; y: number } | null
  highlight?: { x: number; y: number }[]
}>()
const emit = defineEmits<{ move: [x: number, y: number] }>()

interface MiniMapView { mapSize: number; x: number; y: number; radius: number; villages: [number, number, number][] }

const RADIUS = 50
const SIDE = RADIUS * 2 + 1
const PX = 3

const canvas = ref<HTMLCanvasElement | null>(null)
// Drawn at the screen's pixel density so dots and lines stay sharp.
const dpr = ref(1)
const data = ref<MiniMapView | null>(null)
const error = ref<unknown>(null)
let loadingFor = ''

async function load(x: number, y: number) {
  const key = `${x}:${y}`
  if (loadingFor) return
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
  ctx.setTransform(dpr.value, 0, 0, dpr.value, 0, 0)
  const x0 = d.x - RADIUS
  const y0 = d.y - RADIUS
  ctx.fillStyle = '#3b3326'
  ctx.fillRect(0, 0, c.width, c.height)
  // The world itself, then lines every 10 tiles.
  const wx1 = Math.max(0, -x0) * PX
  const wy1 = Math.max(0, -y0) * PX
  const wx2 = Math.min(SIDE, d.mapSize - x0) * PX
  const wy2 = Math.min(SIDE, d.mapSize - y0) * PX
  ctx.fillStyle = '#5d8a2f'
  ctx.fillRect(wx1, wy1, wx2 - wx1, wy2 - wy1)
  ctx.fillStyle = 'rgba(0,0,0,.18)'
  const hair = 1 / dpr.value
  for (let i = 0; i < SIDE; i++) {
    if ((x0 + i) % 10 === 0) ctx.fillRect(i * PX, wy1, hair, wy2 - wy1)
    if ((y0 + i) % 10 === 0) ctx.fillRect(wx1, i * PX, wx2 - wx1, hair)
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
  // Highlighted villages get a bigger dot with a white edge, so they stand out among the others.
  for (const h of props.highlight ?? []) {
    const hx = (h.x - x0) * PX + PX / 2
    const hy = (h.y - y0) * PX + PX / 2
    ctx.fillStyle = '#fff'
    ctx.fillRect(hx - 4, hy - 4, 8, 8)
    ctx.fillStyle = MAP_COLOURS.highlight
    ctx.fillRect(hx - 3, hy - 3, 6, 6)
  }
  if (props.viewWidth && props.viewHeight) {
    // Frame of what the main map shows.
    ctx.strokeStyle = '#fff'
    ctx.lineWidth = hair * 1.5
    const fx = (props.centre.x + 0.5 - props.viewWidth / 2 - x0) * PX
    const fy = (props.centre.y + 0.5 - props.viewHeight / 2 - y0) * PX
    ctx.strokeRect(fx, fy, props.viewWidth * PX, props.viewHeight * PX)
  }
}

// One redraw per animation frame at most, however often the main map moves.
let frame = 0
function schedule() {
  if (frame) return
  frame = requestAnimationFrame(() => {
    frame = 0
    draw()
  })
}
watch([data, () => props.centre.x, () => props.centre.y, () => props.viewWidth, () => props.viewHeight, () => props.current, () => props.highlight], schedule)
onMounted(() => {
  dpr.value = Math.min(3, Math.max(1, Math.round(window.devicePixelRatio || 1)))
  nextTick(draw)
})
onBeforeUnmount(() => cancelAnimationFrame(frame))

let dragging = false
function moveToPointer(e: PointerEvent) {
  const c = canvas.value
  const d = data.value
  if (!c || !d) return
  const rect = c.getBoundingClientRect()
  const tx = ((e.clientX - rect.left) / rect.width) * SIDE
  const ty = ((e.clientY - rect.top) / rect.height) * SIDE
  emit('move', clampCoord(d.x - RADIUS + tx - 0.5, d.mapSize), clampCoord(d.y - RADIUS + ty - 0.5, d.mapSize))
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
      :width="SIDE * PX * dpr"
      :height="SIDE * PX * dpr"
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
  border: 2px solid var(--frame);
  border-radius: 2px;
  cursor: crosshair;
  touch-action: none;
}
</style>
