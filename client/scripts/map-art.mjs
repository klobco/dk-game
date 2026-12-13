// Draws the world map art of the default skin: the grass ground, scenery (forests, groves, lakes, rocks) and the
// village pictures, one per size tier (utils/map.ts VILLAGE_TIERS). Original artwork made from simple shapes.
// Run `node scripts/map-art.mjs` after changing it; the SVG files in public/skins/default/map/ are generated and
// referenced by key in the skin manifest (map.*).
//
// Scenery and villages are drawn on a 100 x 100 canvas that covers one map tile. Forests reach the tile edges so
// neighbouring forest tiles join into one wood. The ground is a seamless 400 x 400 texture covering 4 x 4 tiles.
import { writeFileSync, mkdirSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const OUT = join(dirname(fileURLToPath(import.meta.url)), '../public/skins/default/map')
mkdirSync(OUT, { recursive: true })

let seed = 11
const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647)
const f = n => Math.round(n * 10) / 10
const pts = list => list.map(([x, y]) => `${f(x)},${f(y)}`).join(' ')
const poly = (list, fill, extra = '') => `<polygon points="${pts(list)}" fill="${fill}" ${extra}/>`

const C = {
  outline: '#2e2010',
  grass: '#62902f', grassDark: '#4f7a25', grassLight: '#78a83c',
  dirt: '#b39a62', dirtDark: '#8f7646', dirtLight: '#c9b37c',
  plaster: '#efe2c4', plasterSide: '#c9b48a',
  wood: '#9a6a3c', woodSide: '#6f4724', woodTop: '#b48250',
  roofRed: '#b4492b', roofRedDark: '#7e2f1b',
  thatch: '#d6ae58', thatchDark: '#9e7a2f',
  slate: '#5f6b78', slateDark: '#434c57',
  stone: '#c2baa9', stoneSide: '#958b7a', stoneTop: '#ddd6c7', stoneDark: '#756d60',
  pine: '#2d5a1f', pineDark: '#1f4217', pineLight: '#3d7229',
  leaf: '#3f7a26', leafDark: '#2c5c1a', leafLight: '#5a9634',
  trunk: '#5b3a1e',
  water: '#2f6d9a', waterDeep: '#25587e', waterLight: '#6fa7cf', shore: '#a7a167',
}

const svg = (w, h, body, defs = '') =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">` +
  `<defs><filter id="soft" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="2"/></filter>${defs}</defs>` +
  `${body}</svg>\n`

const shadow = (cx, cy, rx, ry, o = 0.3) =>
  `<ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(rx)}" ry="${f(ry)}" fill="#14200a" opacity="${o}" filter="url(#soft)"/>`

// ---------------------------------------------------------------------------------------------------------
// Ground: soft patches of lighter and darker grass, tufts and a few flowers. Everything that crosses an edge
// is drawn again on the other side, so the texture tiles without seams.
function ground() {
  const W = 400
  const wrap = (x, y, r, draw) => {
    let out = ''
    for (const dx of [-W, 0, W]) for (const dy of [-W, 0, W]) {
      if (x + dx + r < 0 || x + dx - r > W || y + dy + r < 0 || y + dy - r > W) continue
      out += draw(x + dx, y + dy)
    }
    return out
  }
  let g = `<rect width="${W}" height="${W}" fill="${C.grass}"/>`
  let blots = ''
  for (let i = 0; i < 26; i++) {
    const x = rnd() * W, y = rnd() * W, r = 25 + rnd() * 45
    const fill = rnd() < 0.5 ? C.grassDark : C.grassLight
    const o = f(0.25 + rnd() * 0.3)
    blots += wrap(x, y, r + 20, (px, py) => `<ellipse cx="${f(px)}" cy="${f(py)}" rx="${f(r)}" ry="${f(r * 0.7)}" fill="${fill}" opacity="${o}"/>`)
  }
  g += `<g filter="url(#big)">${blots}</g>`
  let tufts = ''
  for (let i = 0; i < 260; i++) {
    const x = rnd() * W, y = rnd() * W
    const c = rnd() < 0.5 ? C.grassDark : C.grassLight
    tufts += wrap(x, y, 6, (px, py) =>
      `<path d="M${f(px - 2.5)} ${f(py)} l1 -4 M${f(px)} ${f(py)} l0 -5 M${f(px + 2.5)} ${f(py)} l-1 -4" stroke="${c}" stroke-width="1" stroke-linecap="round" opacity=".8"/>`)
  }
  g += tufts
  for (let i = 0; i < 40; i++) {
    const x = rnd() * W, y = rnd() * W
    const c = ['#f3e9a2', '#f1f1ea', '#e3a7c6'][i % 3]
    g += wrap(x, y, 3, (px, py) => `<circle cx="${f(px)}" cy="${f(py)}" r="1.1" fill="${c}" opacity=".75"/>`)
  }
  return svg(W, W, g, '<filter id="big" x="-10%" y="-10%" width="120%" height="120%"><feGaussianBlur stdDeviation="12"/></filter>')
}

// ---------------------------------------------------------------------------------------------------------
// Trees and scenery

function pine(x, y, s) {
  const h = 30 * s, w = 13 * s
  let out = shadow(x + 4 * s, y, 9 * s, 3.5 * s, 0.35)
  out += `<rect x="${f(x - 1.4 * s)}" y="${f(y - 5 * s)}" width="${f(2.8 * s)}" height="${f(5 * s)}" fill="${C.trunk}"/>`
  for (let i = 0; i < 3; i++) {
    const top = y - h + i * h * 0.25
    const bot = y - 3 * s - (2 - i) * h * 0.14
    const hw = w * (0.55 + i * 0.22)
    out += poly([[x, top], [x + hw, bot], [x - hw, bot]], C.pine, `stroke="${C.pineDark}" stroke-width=".7" stroke-linejoin="round"`)
    out += poly([[x, top], [x + hw, bot], [x + hw * 0.15, bot]], C.pineDark, 'opacity=".55"')
    out += poly([[x, top + 2], [x - hw * 0.6, bot - 1], [x - hw * 0.3, bot - 1]], C.pineLight, 'opacity=".6"')
  }
  return out
}

function leafTree(x, y, s) {
  let out = shadow(x + 4 * s, y, 11 * s, 4 * s, 0.35)
  out += `<rect x="${f(x - 1.6 * s)}" y="${f(y - 9 * s)}" width="${f(3.2 * s)}" height="${f(9 * s)}" fill="${C.trunk}"/>`
  const r = 9 * s
  out += `<circle cx="${f(x)}" cy="${f(y - 15 * s)}" r="${f(r)}" fill="${C.leaf}" stroke="${C.leafDark}" stroke-width=".8"/>`
  out += `<circle cx="${f(x - 5 * s)}" cy="${f(y - 12 * s)}" r="${f(r * 0.65)}" fill="${C.leaf}" stroke="${C.leafDark}" stroke-width=".8"/>`
  out += `<circle cx="${f(x + 5 * s)}" cy="${f(y - 11 * s)}" r="${f(r * 0.6)}" fill="${C.leafDark}"/>`
  out += `<circle cx="${f(x - 2.5 * s)}" cy="${f(y - 19 * s)}" r="${f(r * 0.45)}" fill="${C.leafLight}" opacity=".85"/>`
  return out
}

/** A dense wood that fills the tile; trees overhang the edges a little so tiles join. */
function forest(variant) {
  seed = 101 + variant * 37
  const trees = []
  // Rows start low enough that the first trees' tips stay inside the tile.
  for (let r = 0; r < 4; r++) {
    const n = 4 + (rnd() < 0.5 ? 1 : 0)
    for (let i = 0; i < n; i++) {
      if (rnd() < 0.12) continue
      const x = 6 + (i + (r % 2) * 0.5) * (92 / n) + (rnd() - 0.5) * 12
      const y = 31 + r * 22 + (rnd() - 0.5) * 9
      trees.push([x, y, 0.8 + rnd() * 0.4, variant === 2 && rnd() < 0.4 ? 'leaf' : 'pine'])
    }
  }
  trees.sort((a, b) => a[1] - b[1])
  let g = `<ellipse cx="50" cy="58" rx="44" ry="38" fill="${C.pineDark}" opacity=".3" filter="url(#soft)"/>`
  for (const [x, y, s, k] of trees) g += k === 'pine' ? pine(x, y, s) : leafTree(x, y, s)
  return svg(100, 100, g)
}

/** A few loose trees on open grass. */
function grove(variant) {
  seed = 211 + variant * 53
  const spots = [[[30, 52], [62, 40], [55, 78]], [[38, 62], [68, 70]], [[25, 42], [48, 66], [75, 50], [70, 85]]][variant]
  const trees = spots.map(([x, y]) => [x + (rnd() - 0.5) * 6, y, 0.85 + rnd() * 0.3, rnd() < 0.6 ? 'leaf' : 'pine'])
  trees.sort((a, b) => a[1] - b[1])
  let g = ''
  for (const [x, y, s, k] of trees) g += k === 'pine' ? pine(x, y, s) : leafTree(x, y, s)
  return svg(100, 100, g)
}

function blob(cx, cy, rx, ry, wobble, n = 14) {
  const list = []
  for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2
    const k = 1 + (rnd() - 0.5) * wobble
    list.push([cx + Math.cos(a) * rx * k, cy + Math.sin(a) * ry * k])
  }
  // smooth closed curve through the points
  let d = ''
  for (let i = 0; i < n; i++) {
    const p0 = list[(i - 1 + n) % n], p1 = list[i], p2 = list[(i + 1) % n], p3 = list[(i + 2) % n]
    if (i === 0) d += `M${f(p1[0])} ${f(p1[1])}`
    const c1 = [p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6]
    const c2 = [p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6]
    d += ` C${f(c1[0])} ${f(c1[1])} ${f(c2[0])} ${f(c2[1])} ${f(p2[0])} ${f(p2[1])}`
  }
  return d + 'Z'
}

function lake(variant) {
  seed = 307 + variant * 71
  const rx = variant ? 40 : 36, ry = variant ? 30 : 27
  const shore = blob(50, 54, rx + 5, ry + 5, 0.22)
  seed = 307 + variant * 71
  const water = blob(50, 54, rx, ry, 0.22)
  let g = `<path d="${shore}" fill="${C.shore}" opacity=".85"/>`
  g += `<path d="${water}" fill="${C.water}" stroke="${C.waterDeep}" stroke-width="1.5"/>`
  g += `<ellipse cx="54" cy="58" rx="${rx * 0.55}" ry="${ry * 0.5}" fill="${C.waterDeep}" opacity=".55" filter="url(#soft)"/>`
  g += `<path d="M32 46 q8 -4 16 0 M56 66 q6 -3 12 0 M40 62 q5 -2 9 0" stroke="${C.waterLight}" stroke-width="1.6" fill="none" stroke-linecap="round" opacity=".8"/>`
  // reeds
  for (const [x, y] of variant ? [[18, 58], [21, 62], [80, 44]] : [[24, 70], [27, 73], [76, 40]]) {
    g += `<path d="M${x} ${y} l-1 -7 M${x + 2} ${y} l1 -8 M${x + 4} ${y} l2 -6" stroke="#4d6b26" stroke-width="1.2" stroke-linecap="round"/>`
  }
  return svg(100, 100, g)
}

function rocks(variant) {
  seed = 401 + variant * 29
  const list = variant ? [[40, 60, 13], [62, 66, 9], [52, 46, 7]] : [[46, 58, 15], [68, 54, 8], [32, 70, 6]]
  let g = ''
  list.sort((a, b) => a[1] - b[1])
  for (const [x, y, r] of list) {
    g += shadow(x + 3, y + 2, r * 1.1, r * 0.45, 0.35)
    g += `<path d="M${x - r} ${y} q${-r * 0.1} ${-r * 0.9} ${r * 0.7} ${-r * 1.1} q${r * 0.9} ${-r * 0.1} ${r * 1.3} ${r * 0.9} q${-r * 0.4} ${r * 0.35} ${-r * 2} ${r * 0.2}z" fill="${C.stone}" stroke="${C.stoneDark}" stroke-width="1"/>`
    g += `<path d="M${x - r * 0.3} ${y - r * 1.05} q${r * 0.8} ${r * 0.1} ${r * 1.0} ${r * 1.0}" fill="none" stroke="${C.stoneSide}" stroke-width="${f(r * 0.35)}" opacity=".6"/>`
    g += `<path d="M${x - r * 0.75} ${y - r * 0.4} q${r * 0.2} ${-r * 0.5} ${r * 0.6} ${-r * 0.6}" fill="none" stroke="${C.stoneTop}" stroke-width="1.5" stroke-linecap="round"/>`
  }
  g += `<path d="M26 76 l-1 -5 M28 76 l1 -6 M74 72 l-1 -5 M76 72 l1 -5" stroke="${C.grassDark}" stroke-width="1.2" stroke-linecap="round"/>`
  return svg(100, 100, g)
}

// ---------------------------------------------------------------------------------------------------------
// Villages. Seen from above at an angle: things further back (smaller y) are drawn first.

function house(x, y, w, { roof = C.thatch, roofDark = C.thatchDark, wall = C.plaster, wallSide = C.plasterSide, h = null } = {}) {
  const hh = h ?? w * 0.55
  const d = w * 0.45
  const s = `stroke="${C.outline}" stroke-width=".8" stroke-linejoin="round"`
  let out = shadow(x + w * 0.6, y + 1, w * 0.75, w * 0.25, 0.3)
  out += poly([[x + w, y], [x + w + d * 0.5, y - d * 0.35], [x + w + d * 0.5, y - d * 0.35 - hh], [x + w, y - hh]], wallSide, s)
  out += poly([[x, y], [x + w, y], [x + w, y - hh], [x, y - hh]], wall, s)
  out += `<rect x="${f(x + w * 0.4)}" y="${f(y - hh * 0.6)}" width="${f(w * 0.2)}" height="${f(hh * 0.6)}" fill="${C.woodSide}"/>`
  // roof: front slope and the gable end on the right
  const rh = w * 0.5
  out += poly([[x + w, y - hh], [x + w + d * 0.5, y - hh - d * 0.35], [x + w + d * 0.25, y - hh - rh * 0.9]], roofDark, s)
  out += poly([[x - 1.5, y - hh + 1], [x + w + 1, y - hh + 1], [x + w + d * 0.25, y - hh - rh * 0.9], [x + d * 0.25 - 1, y - hh - rh * 0.9]], roof, s)
  out += `<line x1="${f(x + d * 0.25 - 1)}" y1="${f(y - hh - rh * 0.9)}" x2="${f(x + w + d * 0.25)}" y2="${f(y - hh - rh * 0.9)}" stroke="${roofDark}" stroke-width="1.2"/>`
  return out
}

function tower(x, y, r, h, { roof = C.slate, roofDark = C.slateDark, stone = true, flag = null } = {}) {
  const front = stone ? C.stone : C.wood
  const side = stone ? C.stoneSide : C.woodSide
  const s = `stroke="${C.outline}" stroke-width=".8"`
  let out = shadow(x + r * 0.8, y + 1, r * 1.3, r * 0.45, 0.35)
  out += `<rect x="${f(x - r)}" y="${f(y - h)}" width="${f(r * 2)}" height="${f(h)}" fill="${front}" ${s}/>`
  out += `<rect x="${f(x + r * 0.2)}" y="${f(y - h)}" width="${f(r * 0.8)}" height="${f(h)}" fill="${side}" opacity=".7"/>`
  out += `<ellipse cx="${f(x)}" cy="${f(y)}" rx="${f(r)}" ry="${f(r * 0.35)}" fill="${side}" opacity=".5"/>`
  out += `<rect x="${f(x - r * 0.25)}" y="${f(y - h * 0.65)}" width="${f(r * 0.5)}" height="${f(r * 0.7)}" fill="${C.outline}"/>`
  if (roof) {
    out += poly([[x - r - 1.5, y - h + 1], [x + r + 1.5, y - h + 1], [x, y - h - r * 2.2]], roof, s)
    out += poly([[x, y - h - r * 2.2], [x + r + 1.5, y - h + 1], [x + r * 0.3, y - h + 1]], roofDark, 'opacity=".7"')
    if (flag) {
      const ty = y - h - r * 2.2
      out += `<line x1="${f(x)}" y1="${f(ty)}" x2="${f(x)}" y2="${f(ty - 8)}" stroke="${C.outline}" stroke-width=".8"/>`
      out += poly([[x, ty - 8], [x + 7, ty - 6], [x, ty - 4]], flag)
    }
  } else {
    // battlements
    for (let i = 0; i < 3; i++) out += `<rect x="${f(x - r + i * r * 0.8)}" y="${f(y - h - r * 0.45)}" width="${f(r * 0.45)}" height="${f(r * 0.5)}" fill="${C.stoneTop}" ${s}/>`
  }
  return out
}

/** The main hall / keep in the middle; grows with the tier. */
function keep(x, y, size, { stone, roof = C.roofRed, roofDark = C.roofRedDark, towers = 0, flag = null }) {
  let out = ''
  const w = size, hh = size * 0.75
  if (towers >= 2) out += tower(x - w * 0.1, y - w * 0.32, w * 0.16, hh * 1.25, { roof, roofDark })
  if (towers >= 3) out += tower(x + w * 1.05, y - w * 0.32, w * 0.16, hh * 1.25, { roof, roofDark })
  out += house(x, y, w, stone
    ? { roof, roofDark, wall: C.stone, wallSide: C.stoneSide, h: hh }
    : { roof, roofDark, wall: C.plaster, wallSide: C.plasterSide, h: hh })
  if (towers >= 1) out += tower(x + w * 0.5, y + w * 0.05, w * 0.2, hh * 1.7, { roof, roofDark, flag })
  return out
}

/** A ring wall drawn in two halves around the houses: the back before them, the front after. */
function ringWall(cx, cy, rx, ry, kind) {
  const arc = (from, to) => {
    const list = []
    for (let a = from; a <= to; a += 6) {
      const r = (a * Math.PI) / 180
      list.push([cx + rx * Math.cos(r), cy + ry * Math.sin(r)])
    }
    return list
  }
  const draw = list => {
    let out = ''
    if (kind === 'palisade') {
      for (const [x, y] of list) {
        out += `<path d="M${f(x - 1.6)} ${f(y + 2)} V${f(y - 6)} l1.6 -2.5 l1.6 2.5 V${f(y + 2)}z" fill="${C.wood}" stroke="${C.outline}" stroke-width=".5"/>`
      }
    } else {
      const d = 'M' + list.map(([x, y]) => `${f(x)} ${f(y)}`).join(' L')
      out += `<path d="${d}" stroke="${C.outline}" stroke-width="7" fill="none" stroke-linejoin="round" transform="translate(0 2)"/>`
      out += `<path d="${d}" stroke="${C.stoneSide}" stroke-width="5.5" fill="none" stroke-linejoin="round" transform="translate(0 2)"/>`
      out += `<path d="${d}" stroke="${C.stoneTop}" stroke-width="4" fill="none" stroke-linejoin="round" transform="translate(0 -1)"/>`
      out += `<path d="${d}" stroke="${C.stoneDark}" stroke-width="4" fill="none" stroke-dasharray="2 2.5" opacity=".45" transform="translate(0 -2.5)"/>`
    }
    return out
  }
  // the gate gap faces the viewer (90 degrees)
  return { back: draw(arc(180, 360)), front: draw(arc(0, 78)) + draw(arc(102, 180)) }
}

function village(tier) {
  seed = 503 + tier * 17
  const T = [
    { patch: [24, 15], houses: [[40, 66, 16]], fields: [[64, 66]] },
    { patch: [30, 18], houses: [[30, 60, 13], [54, 57, 14], [42, 76, 13]], fields: [[70, 70]] },
    { patch: [32, 19], houses: [[28, 60, 11], [50, 54, 12], [64, 64, 11], [40, 74, 11]], wall: ['palisade', 34, 21], hall: [44, 66, 16, false] },
    { patch: [37, 22], houses: [[22, 62, 10], [38, 52, 10], [66, 54, 10], [70, 70, 10], [30, 76, 10]], wall: ['palisade', 38, 24], hall: [44, 68, 18, false, 1], towers: [[16, 56, 4, 14, false], [84, 56, 4, 14, false]] },
    { patch: [40, 25], houses: [[22, 64, 10], [70, 62, 10], [30, 78, 9], [64, 78, 9], [52, 50, 9]], wall: ['stone', 40, 25], hall: [38, 68, 22, true, 1], towers: [[11, 58, 5, 16], [89, 58, 5, 16]] },
    { patch: [43, 27], houses: [[20, 66, 9], [74, 64, 9], [28, 80, 9], [66, 80, 9], [24, 52, 8], [72, 50, 8]], wall: ['stone', 42, 27], hall: [37, 66, 25, true, 2], towers: [[8, 58, 5.5, 18], [92, 58, 5.5, 18], [50, 32, 5, 15], [24, 81, 5, 14], [76, 81, 5, 14]] },
    { patch: [46, 30], houses: [[18, 66, 9], [78, 64, 9], [26, 82, 9], [68, 82, 9], [20, 52, 8], [76, 50, 8], [46, 84, 8]], wall: ['stone', 45, 29], hall: [34, 64, 30, true, 3, '#e0b83a'], towers: [[5, 58, 6, 20], [95, 58, 6, 20], [30, 33, 5.5, 17], [70, 33, 5.5, 17], [22, 84, 6, 17], [78, 84, 6, 17]] },
  ][tier]
  const cx = 50, cy = 60
  let g = `<ellipse cx="${cx}" cy="${cy + 2}" rx="${T.patch[0] + 4}" ry="${T.patch[1] + 4}" fill="#14200a" opacity=".25" filter="url(#soft)"/>`
  g += `<ellipse cx="${cx}" cy="${cy}" rx="${T.patch[0]}" ry="${T.patch[1]}" fill="${tier >= 4 ? C.dirtLight : C.dirt}" stroke="${C.dirtDark}" stroke-width="1"/>`
  // paths
  g += `<path d="M${cx} ${cy + T.patch[1]} q-2 -10 0 -${T.patch[1]}" stroke="${C.dirtLight}" stroke-width="3" fill="none" opacity=".8"/>`
  for (const [x, y] of T.fields ?? []) {
    g += `<g transform="translate(${x} ${y}) skewX(-20)"><rect x="-7" y="-5" width="14" height="10" fill="#c9a94a" stroke="${C.dirtDark}" stroke-width=".7"/>` +
      `<path d="M-7 -2 h14 M-7 1 h14 M-7 4 h14" stroke="${C.thatchDark}" stroke-width=".7"/></g>`
  }
  const wall = T.wall ? ringWall(cx, cy, T.wall[1], T.wall[2], T.wall[0]) : null
  if (wall) g += wall.back
  const items = []
  for (const [x, y, w] of T.houses) {
    const roofs = tier >= 4 && rnd() < 0.6 ? { roof: C.roofRed, roofDark: C.roofRedDark } : rnd() < 0.3 && tier >= 2 ? { roof: C.slate, roofDark: C.slateDark } : {}
    items.push([y, house(x - w / 2, y, w, roofs)])
  }
  if (T.hall) {
    const [x, y, size, stone, towers = 0, flag = null] = T.hall
    items.push([y, keep(x - size / 2 + 6, y, size, { stone, towers, flag, ...(stone ? {} : { roof: C.thatch, roofDark: C.thatchDark }) })])
  }
  for (const [x, y, r, h, stone = true] of T.towers ?? []) {
    items.push([y, tower(x, y, r, h, stone ? { roof: tier >= 5 ? C.roofRed : C.slate, roofDark: tier >= 5 ? C.roofRedDark : C.slateDark } : { stone: false, roof: C.thatch, roofDark: C.thatchDark })])
  }
  items.sort((a, b) => a[0] - b[0])
  // towers on the front of the wall go after the wall's front half
  const front = items.filter(([y]) => wall && y > cy + T.wall[2] - 6)
  for (const [y, s] of items) if (!front.some(i => i[1] === s)) g += s
  if (wall) g += wall.front
  for (const [, s] of front) g += s
  // Small villages are drawn larger so every tier fills its tile; the biggest already does.
  const k = [1.55, 1.38, 1.26, 1.15, 1.08, 1.03, 1][tier]
  return svg(100, 100, `<g transform="translate(50 56) scale(${k}) translate(-50 -58)">${g}</g>`)
}

writeFileSync(join(OUT, 'ground.svg'), ground())
for (let v = 0; v < 3; v++) writeFileSync(join(OUT, `forest-${v + 1}.svg`), forest(v))
for (let v = 0; v < 3; v++) writeFileSync(join(OUT, `grove-${v + 1}.svg`), grove(v))
for (let v = 0; v < 2; v++) writeFileSync(join(OUT, `lake-${v + 1}.svg`), lake(v))
for (let v = 0; v < 2; v++) writeFileSync(join(OUT, `rocks-${v + 1}.svg`), rocks(v))
for (let t = 0; t < 7; t++) writeFileSync(join(OUT, `village-${t + 1}.svg`), village(t))
console.log('map art written to', OUT)
