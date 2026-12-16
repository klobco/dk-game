// Draws the world map on one <canvas>. The landscape is painted in chunks of CHUNK x CHUNK tiles into small
// off-screen canvases that are kept while they stay near the view, so a frame while dragging only copies a
// handful of finished pictures: no DOM nodes per tile, no Vue re-render per frame.
import {
  MAP_COLOURS, MAP_TILE_RATIO, PICTURE_SCALE, scenery, sceneryIcon, villageKind, villagePicture, type MapVillage,
} from './map'

const CHUNK = 8 // a multiple of the ground texture's 4 tiles, so the texture lines up across chunks
const MAX_CHUNKS = 36
const OUTSIDE = '#26301a'
const AXIS_LEFT = 30
const AXIS_BOTTOM = 18

export interface MapTile { x: number; y: number }

export class MapRenderer {
  camX = 0
  camY = 0
  mapSize = 500
  currentId: number | null = null
  selected: MapTile | null = null
  hover: MapTile | null = null
  /** Called after every frame with the screen position of tile (0, 0), for overlays that follow the map. */
  onFrame: ((ox: number, oy: number) => void) | null = null

  private ctx: CanvasRenderingContext2D
  private w = 0
  private h = 0
  private dpr = 1
  private tw = 56
  private th = 40
  private villages = new Map<string, MapVillage>()
  private chunks = new Map<string, HTMLCanvasElement>()
  private images = new Map<string, HTMLImageElement>()
  private sprites = new Map<string, HTMLCanvasElement>()
  private pattern: CanvasPattern | null = null
  private frame = 0

  constructor(private canvas: HTMLCanvasElement, private resolve: (key: string) => string) {
    this.ctx = canvas.getContext('2d', { alpha: false })!
  }

  get tileWidth() { return this.tw }
  get tileHeight() { return this.th }
  get width() { return this.w }
  get height() { return this.h }

  setSize(w: number, h: number, dpr: number, tileWidth: number) {
    const th = Math.round(tileWidth / MAP_TILE_RATIO)
    const scaleChanged = dpr !== this.dpr || tileWidth !== this.tw
    this.w = w
    this.h = h
    this.dpr = dpr
    this.tw = tileWidth
    this.th = th
    this.canvas.width = Math.round(w * dpr)
    this.canvas.height = Math.round(h * dpr)
    if (scaleChanged) this.reset()
    this.draw()
  }

  /** Forget every painted picture, for example after the skin changed. */
  reset() {
    this.chunks.clear()
    this.sprites.clear()
    this.pattern = null
    this.request()
  }

  setVillages(villages: Map<string, MapVillage>, area?: { x1: number; y1: number; x2: number; y2: number }) {
    this.villages = villages
    if (!area) this.chunks.clear()
    else {
      // Pictures reach one tile into the neighbouring chunks.
      for (let cy = Math.floor((area.y1 - 1) / CHUNK); cy <= Math.floor((area.y2 + 1) / CHUNK); cy++) {
        for (let cx = Math.floor((area.x1 - 1) / CHUNK); cx <= Math.floor((area.x2 + 1) / CHUNK); cx++) this.chunks.delete(`${cx}:${cy}`)
      }
    }
    this.request()
  }

  /** Screen position (CSS pixels, inside the canvas) of the top-left corner of tile (0, 0). */
  offset() {
    const snap = (v: number) => Math.round(v * this.dpr) / this.dpr
    return { ox: snap(this.w / 2 - (this.camX + 0.5) * this.tw), oy: snap(this.h / 2 - (this.camY + 0.5) * this.th) }
  }

  tileAt(px: number, py: number): MapTile | null {
    const { ox, oy } = this.offset()
    const x = Math.floor((px - ox) / this.tw)
    const y = Math.floor((py - oy) / this.th)
    if (x < 0 || y < 0 || x >= this.mapSize || y >= this.mapSize) return null
    return { x, y }
  }

  request() {
    if (this.frame) return
    this.frame = requestAnimationFrame(() => {
      this.frame = 0
      this.draw()
    })
  }

  destroy() {
    cancelAnimationFrame(this.frame)
    this.chunks.clear()
    this.sprites.clear()
    this.onFrame = null
  }

  // ---- Pictures ----

  private image(key: string): HTMLImageElement | null {
    const url = this.resolve(key)
    let img = this.images.get(url)
    if (!img) {
      img = new Image()
      img.decoding = 'async'
      img.onload = () => {
        // Repaint what used it; cheap, since chunks are small.
        this.chunks.clear()
        this.request()
      }
      img.src = url
      this.images.set(url, img)
    }
    return img.complete && img.naturalWidth > 0 ? img : null
  }

  /** The picture rasterised once at the size it is drawn, so painting a chunk is plain bitmap copies. */
  private sprite(key: string, w: number, h: number): HTMLCanvasElement | null {
    const id = `${key}@${w}x${h}`
    const cached = this.sprites.get(id)
    if (cached) return cached
    const img = this.image(key)
    if (!img) return null
    const c = document.createElement('canvas')
    c.width = w
    c.height = h
    c.getContext('2d')!.drawImage(img, 0, 0, w, h)
    this.sprites.set(id, c)
    return c
  }

  private groundPattern(ctx: CanvasRenderingContext2D): CanvasPattern | null {
    if (this.pattern) return this.pattern
    const tile = this.sprite('map.ground', Math.round(this.tw * 4 * this.dpr), Math.round(this.th * 4 * this.dpr))
    if (!tile) return null
    const p = ctx.createPattern(tile, 'repeat')
    if (!p) return null
    p.setTransform(new DOMMatrix().scale(1 / this.dpr))
    this.pattern = p
    return p
  }

  // ---- Painting ----

  private chunk(cx: number, cy: number): HTMLCanvasElement {
    const key = `${cx}:${cy}`
    const hit = this.chunks.get(key)
    if (hit) {
      // most recently used goes last
      this.chunks.delete(key)
      this.chunks.set(key, hit)
      return hit
    }
    const { tw, th, dpr } = this
    const c = document.createElement('canvas')
    c.width = Math.round(CHUNK * tw * dpr)
    c.height = Math.round(CHUNK * th * dpr)
    const ctx = c.getContext('2d', { alpha: false })!
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
    const x0 = cx * CHUNK
    const y0 = cy * CHUNK
    const size = this.mapSize

    // Ground, and the dark edge of the world.
    ctx.fillStyle = OUTSIDE
    ctx.fillRect(0, 0, CHUNK * tw, CHUNK * th)
    const pattern = this.groundPattern(ctx)
    const inX1 = Math.max(0, -x0)
    const inY1 = Math.max(0, -y0)
    const inX2 = Math.min(CHUNK, size - x0)
    const inY2 = Math.min(CHUNK, size - y0)
    if (inX2 > inX1 && inY2 > inY1) {
      ctx.fillStyle = pattern ?? '#5f731e'
      ctx.fillRect(inX1 * tw, inY1 * th, (inX2 - inX1) * tw, (inY2 - inY1) * th)
    }

    // Thin lines every 5 tiles (and stronger ones every 100) help to read coordinates without a full grid.
    for (let i = 0; i <= CHUNK; i++) {
      const gx = x0 + i
      const gy = y0 + i
      if (gx > 0 && gx < size && gx % 5 === 0) {
        ctx.fillStyle = gx % 100 === 0 ? 'rgba(12, 20, 4, .55)' : 'rgba(18, 32, 6, .3)'
        ctx.fillRect(i * tw - 0.5, inY1 * th, gx % 100 === 0 ? 2 : 1, (inY2 - inY1) * th)
      }
      if (gy > 0 && gy < size && gy % 5 === 0) {
        ctx.fillStyle = gy % 100 === 0 ? 'rgba(12, 20, 4, .55)' : 'rgba(18, 32, 6, .3)'
        ctx.fillRect(inX1 * tw, i * th - 0.5, (inX2 - inX1) * tw, gy % 100 === 0 ? 2 : 1)
      }
    }

    // Scenery and villages, back rows first; one tile of margin so pictures that reach over the edge join up.
    const pw = Math.round(tw * PICTURE_SCALE * dpr)
    const ph = Math.round(th * PICTURE_SCALE * dpr)
    const dx = (tw * (PICTURE_SCALE - 1)) / 2
    const dy = (th * (PICTURE_SCALE - 1)) / 2
    for (let y = y0 - 1; y <= y0 + CHUNK; y++) {
      if (y < 0 || y >= size) continue
      for (let x = x0 - 1; x <= x0 + CHUNK; x++) {
        if (x < 0 || x >= size) continue
        const v = this.villages.get(`${x}:${y}`)
        let pic: string | null = null
        if (v) pic = villagePicture(v)
        else {
          const s = scenery(x, y)
          if (s) pic = sceneryIcon(s, x, y)
        }
        if (!pic) continue
        const px = (x - x0) * tw
        const py = (y - y0) * th
        if (v && this.currentId === v.id) {
          const glow = ctx.createRadialGradient(px + tw / 2, py + th * 0.55, 2, px + tw / 2, py + th * 0.55, tw * 0.6)
          glow.addColorStop(0, 'rgba(255, 250, 215, .55)')
          glow.addColorStop(1, 'rgba(255, 250, 215, 0)')
          ctx.fillStyle = glow
          ctx.fillRect(px - tw * 0.2, py - th * 0.2, tw * 1.4, th * 1.4)
        }
        const sp = this.sprite(pic, pw, ph)
        if (sp) ctx.drawImage(sp, px - dx, py - dy, tw * PICTURE_SCALE, th * PICTURE_SCALE)
      }
    }

    // Owner dots and bonus stars on top, only for this chunk's own tiles.
    const r = Math.max(2.5, Math.round(tw / 18))
    for (let y = y0; y < y0 + CHUNK; y++) {
      for (let x = x0; x < x0 + CHUNK; x++) {
        const v = this.villages.get(`${x}:${y}`)
        if (!v) continue
        const px = (x - x0) * tw
        const py = (y - y0) * th
        const kind = villageKind(v, this.currentId)
        ctx.beginPath()
        ctx.arc(px + r + 3, py + r + 2, r, 0, Math.PI * 2)
        ctx.fillStyle = MAP_COLOURS[kind]
        ctx.fill()
        ctx.lineWidth = 1
        ctx.strokeStyle = 'rgba(10, 8, 4, .9)'
        ctx.stroke()
        if (v.bonus) {
          ctx.font = `700 ${Math.round(th * 0.32)}px sans-serif`
          ctx.textAlign = 'right'
          ctx.textBaseline = 'top'
          ctx.lineWidth = 3
          ctx.strokeStyle = 'rgba(20, 12, 0, .85)'
          ctx.strokeText('★', px + tw - 2, py + 1)
          ctx.fillStyle = '#ffd75a'
          ctx.fillText('★', px + tw - 2, py + 1)
        }
      }
    }

    this.chunks.set(key, c)
    while (this.chunks.size > MAX_CHUNKS) this.chunks.delete(this.chunks.keys().next().value!)
    return c
  }

  draw() {
    const { ctx, w, h, tw, th, dpr } = this
    if (!w || !h) return
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
    ctx.fillStyle = OUTSIDE
    ctx.fillRect(0, 0, w, h)
    const { ox, oy } = this.offset()
    const cw = CHUNK * tw
    const ch = CHUNK * th
    const cx1 = Math.floor(-ox / cw)
    const cy1 = Math.floor(-oy / ch)
    const cx2 = Math.floor((w - ox) / cw)
    const cy2 = Math.floor((h - oy) / ch)
    const last = Math.floor((this.mapSize - 1) / CHUNK)
    for (let cy = Math.max(0, cy1); cy <= Math.min(last, cy2); cy++) {
      for (let cx = Math.max(0, cx1); cx <= Math.min(last, cx2); cx++) {
        ctx.drawImage(this.chunk(cx, cy), ox + cx * cw, oy + cy * ch, cw, ch)
      }
    }

    // Hovered and picked village: a light ring on the ground around it.
    for (const [t, alpha] of [[this.hover, 0.45], [this.selected, 0.95]] as const) {
      if (!t) continue
      ctx.beginPath()
      ctx.ellipse(ox + (t.x + 0.5) * tw, oy + (t.y + 0.58) * th, tw * 0.52, th * 0.5, 0, 0, Math.PI * 2)
      ctx.lineWidth = 2
      ctx.strokeStyle = `rgba(255, 246, 208, ${alpha})`
      ctx.stroke()
    }

    this.drawAxes(ox, oy)
    this.onFrame?.(ox, oy)
  }

  private drawAxes(ox: number, oy: number) {
    const { ctx, w, h, tw, th } = this
    // Numbers straight on the land with a dark outline, over a faint shade along the two edges.
    ctx.fillStyle = 'rgba(20, 26, 6, .28)'
    ctx.fillRect(0, 0, AXIS_LEFT, h - AXIS_BOTTOM)
    ctx.fillRect(0, h - AXIS_BOTTOM, w, AXIS_BOTTOM)
    ctx.font = '700 11px "Source Sans 3", sans-serif'
    ctx.textBaseline = 'middle'
    ctx.textAlign = 'center'
    ctx.lineWidth = 3
    ctx.lineJoin = 'round'
    ctx.strokeStyle = 'rgba(16, 20, 4, .85)'
    ctx.fillStyle = '#f3ead2'
    const label = (text: string, x: number, y: number) => {
      ctx.strokeText(text, x, y)
      ctx.fillText(text, x, y)
    }
    for (let x = Math.max(0, Math.floor((AXIS_LEFT - ox) / tw)); x < this.mapSize; x++) {
      const cx = ox + (x + 0.5) * tw
      if (cx > w) break
      if (cx - 12 < AXIS_LEFT) continue
      label(String(x), cx, h - AXIS_BOTTOM / 2)
    }
    for (let y = Math.max(0, Math.floor(-oy / th)); y < this.mapSize; y++) {
      const cy = oy + (y + 0.5) * th
      if (cy > h - AXIS_BOTTOM - 6) break
      if (cy < 6) continue
      label(String(y), AXIS_LEFT / 2, cy)
    }
  }
}
