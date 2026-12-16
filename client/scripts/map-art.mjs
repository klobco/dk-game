// Draws the world map art of the default skin: the ground, scenery (forests, groves, lakes, rocks) and the
// village pictures, one per size tier (utils/map.ts VILLAGE_TIERS), each in a player and an unowned (grey) look.
// Original artwork made from simple shapes. Run `node scripts/map-art.mjs` after changing it; the SVG files in
// public/skins/default/map/ are generated and referenced by key in the skin manifest (map.*).
//
// Map tiles are wider than tall (MAP_TILE_RATIO in utils/map.ts = 1.4). Every scenery and village picture is a
// 210 x 150 canvas that covers 1.5 x 1.5 tiles centred on its tile (the tile itself is x 35-175, y 25-125), so
// trees and walls may reach a little over the tile's edges and neighbouring forest tiles join into one wood.
// The ground is a seamless 560 x 400 texture covering 4 x 4 tiles.
import { writeFileSync, mkdirSync, readdirSync, unlinkSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const OUT = join(dirname(fileURLToPath(import.meta.url)), '../public/skins/default/map')
mkdirSync(OUT, { recursive: true })
for (const file of readdirSync(OUT)) if (file.endsWith('.svg')) unlinkSync(join(OUT, file))

let seed = 11
const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647)
const f = n => Math.round(n * 10) / 10
const pts = list => list.map(([x, y]) => `${f(x)},${f(y)}`).join(' ')
const poly = (list, fill, extra = '') => `<polygon points="${pts(list)}" fill="${fill}" ${extra}/>`

const W = 210, H = 150
// Small villages are drawn larger than big ones, so every village fills about two thirds of its tile.
const VILLAGE_SCALE = [1.75, 1.55, 1.35, 1.2, 1.08, 1.0, 0.97]
const CX = 105, CY = 75

const C = {
  outline: '#26180a',
  ground: '#5f731e', groundDark: '#52661a', groundLight: '#6b8024',
  forestFloor: '#3a4d14',
  pine: '#223d1b', pineDark: '#142a10', pineLight: '#35562a',
  trunk: '#3d2a14',
  water: '#2c4f7c', waterDeep: '#213e66', waterLight: '#5d82ad', shore: '#8f8a4c',
  stone: '#a7a394', stoneSide: '#7c786b', stoneTop: '#c9c5b6', stoneDark: '#57544b',
}

// Player villages: warm thatch and timber. Unowned villages: the same shapes, weathered grey.
const PALETTES = {
  player: {
    clearing: '#8f9a4a', clearingEdge: '#5d5a2a', path: '#b7aa6a',
    roof: '#d98a2b', roofDark: '#a35f17', roofRed: '#b9472a', roofRedDark: '#80301b',
    wall: '#ead9aa', wallSide: '#bda877',
    timber: '#6b3a1a', timberDark: '#3f220c', timberLight: '#93592f',
    stone: '#b8b2a2', stoneSide: '#8c8676', stoneTop: '#d8d3c4', stoneDark: '#615c50',
    field: '#c9a94a', fieldLine: '#9a7c2c', flag: '#e0b83a',
  },
  // Light stone and pale earth with dark edges, so unowned villages stand out from the meadow too.
  barbarian: {
    clearing: '#93995a', clearingEdge: '#6a6c3c', path: '#a9a777',
    roof: '#d2cdc2', roofDark: '#8f897d', roofRed: '#c4bcb0', roofRedDark: '#857d72',
    wall: '#ece8de', wallSide: '#b3ad9f',
    timber: '#6e685e', timberDark: '#2e2b26', timberLight: '#9a9488',
    stone: '#c9c5ba', stoneSide: '#99948a', stoneTop: '#e4e0d6', stoneDark: '#57534b',
    field: '#9c9670', fieldLine: '#77724f', flag: '#8d877c',
  },
}

const svg = (body, defs = '', w = W, h = H) =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">` +
  `<defs><filter id="soft" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="2.5"/></filter>${defs}</defs>` +
  `${body}</svg>\n`

const shadow = (cx, cy, rx, ry, o = 0.3) =>
  `<ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(rx)}" ry="${f(ry)}" fill="#0c1404" opacity="${o}" filter="url(#soft)"/>`

// Smooth closed curve through wobbly points around an ellipse.
function blob(cx, cy, rx, ry, wobble, n = 14) {
  const list = []
  for (let i = 0; i < n; i++) {
    const a = (i / n) * Math.PI * 2
    const k = 1 + (rnd() - 0.5) * wobble
    list.push([cx + Math.cos(a) * rx * k, cy + Math.sin(a) * ry * k])
  }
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

// ---------------------------------------------------------------------------------------------------------
// Ground: an even olive meadow with a fine grain, so the map reads calm and the villages stand out.
// Everything that crosses an edge is drawn again on the other side, so the texture tiles without seams.
function ground() {
  const GW = 560, GH = 400
  const wrap = (x, y, r, draw) => {
    let out = ''
    for (const dx of [-GW, 0, GW]) for (const dy of [-GH, 0, GH]) {
      if (x + dx + r < 0 || x + dx - r > GW || y + dy + r < 0 || y + dy - r > GH) continue
      out += draw(x + dx, y + dy)
    }
    return out
  }
  seed = 7
  let g = `<rect width="${GW}" height="${GH}" fill="${C.ground}"/>`
  let blots = ''
  for (let i = 0; i < 22; i++) {
    const x = rnd() * GW, y = rnd() * GH, r = 40 + rnd() * 60
    const fill = rnd() < 0.5 ? C.groundDark : C.groundLight
    const o = f(0.1 + rnd() * 0.12)
    blots += wrap(x, y, r + 30, (px, py) => `<ellipse cx="${f(px)}" cy="${f(py)}" rx="${f(r)}" ry="${f(r * 0.7)}" fill="${fill}" opacity="${o}"/>`)
  }
  g += `<g filter="url(#big)">${blots}</g>`
  // fine grain: short strokes of lighter and darker grass
  let grain = ''
  for (let i = 0; i < 1400; i++) {
    const x = rnd() * GW, y = rnd() * GH
    const c = rnd() < 0.5 ? '#4f6217' : '#72872a'
    grain += wrap(x, y, 3, (px, py) => `<path d="M${f(px)} ${f(py)}v-2.2" stroke="${c}" stroke-width="1.1" opacity=".55"/>`)
  }
  g += grain
  return svg(g, '<filter id="big" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="16"/></filter>', GW, GH)
}

// ---------------------------------------------------------------------------------------------------------
// Trees and scenery

/** A small dark conifer seen from above at an angle; (x, y) is the foot of the trunk. */
function pine(x, y, s) {
  const h = 22 * s, w = 7 * s
  let out = `<ellipse cx="${f(x + 4 * s)}" cy="${f(y)}" rx="${f(6 * s)}" ry="${f(2.2 * s)}" fill="#0c1404" opacity=".25"/>`
  out += `<rect x="${f(x - 0.9 * s)}" y="${f(y - 3 * s)}" width="${f(1.8 * s)}" height="${f(3 * s)}" fill="${C.trunk}"/>`
  for (let i = 0; i < 3; i++) {
    const top = y - h + i * h * 0.24
    const bot = y - 2 * s - (2 - i) * h * 0.15
    const hw = w * (0.55 + i * 0.25)
    out += poly([[x, top], [x + hw, bot], [x - hw, bot]], C.pine, `stroke="${C.pineDark}" stroke-width=".6" stroke-linejoin="round"`)
    out += poly([[x, top], [x + hw, bot], [x + hw * 0.1, bot]], C.pineDark, 'opacity=".6"')
    out += poly([[x, top + 1.5], [x - hw * 0.65, bot - 0.8], [x - hw * 0.25, bot - 0.8]], C.pineLight, 'opacity=".7"')
  }
  return out
}

const drawTrees = trees => trees.sort((a, b) => a[1] - b[1]).map(([x, y, s]) => pine(x, y, s)).join('')

/** A dense wood that covers its tile; the trees reach over the edges a little so forest tiles join. */
function forest(variant) {
  seed = 101 + variant * 37
  const trees = []
  // Rows of trees from the top edge of the tile to a little below it, packed so the ground hardly shows.
  const rows = 6, cols = 9
  for (let r = 0; r < rows; r++) {
    for (let i = 0; i < cols; i++) {
      if (rnd() < 0.1) continue
      const x = 30 + (i + (r % 2) * 0.5) * (150 / cols) + (rnd() - 0.5) * 9
      const y = 40 + r * 17.5 + (rnd() - 0.5) * 8
      trees.push([x, y, 0.72 + rnd() * 0.28])
    }
  }
  seed = 131 + variant * 19
  let g = `<path d="${blob(CX, CY + 6, 76, 52, 0.16, 18)}" fill="${C.forestFloor}" opacity=".55" filter="url(#soft)"/>`
  g += drawTrees(trees)
  return svg(g)
}

/** A few loose conifers on open ground, like the edge of a wood. */
function grove(variant) {
  seed = 211 + variant * 53
  const spots = [
    [[70, 70], [92, 62], [84, 92], [128, 84]],
    [[80, 82], [118, 76], [132, 98]],
    [[60, 64], [98, 88], [140, 62], [124, 104], [76, 104]],
  ][variant]
  return svg(drawTrees(spots.map(([x, y]) => [x + (rnd() - 0.5) * 8, y, 0.85 + rnd() * 0.3])))
}

function lake(variant) {
  seed = 307 + variant * 71
  const rx = variant ? 58 : 50, ry = variant ? 34 : 30
  const shore = blob(CX, CY + 4, rx + 7, ry + 6, 0.2)
  seed = 307 + variant * 71
  const water = blob(CX, CY + 4, rx, ry, 0.2)
  let g = `<path d="${shore}" fill="${C.shore}" opacity=".9" filter="url(#soft)"/>`
  g += `<path d="${water}" fill="${C.water}" stroke="${C.waterDeep}" stroke-width="2"/>`
  g += `<ellipse cx="${CX + 6}" cy="${CY + 9}" rx="${rx * 0.6}" ry="${ry * 0.5}" fill="${C.waterDeep}" opacity=".6" filter="url(#soft)"/>`
  g += `<path d="M${CX - 30} ${CY - 6} q10 -4 20 0 M${CX + 8} ${CY + 14} q8 -3 16 0 M${CX - 12} ${CY + 10} q6 -2 11 0" stroke="${C.waterLight}" stroke-width="1.6" fill="none" stroke-linecap="round" opacity=".7"/>`
  const trees = variant ? [[CX - rx - 4, CY + 2, 0.8], [CX + rx + 2, CY - 10, 0.85]] : [[CX + rx + 4, CY + 14, 0.8]]
  return svg(g + drawTrees(trees))
}

function rocks(variant) {
  seed = 401 + variant * 29
  const list = variant ? [[96, 84, 15], [124, 90, 10], [110, 70, 8]] : [[104, 82, 17], [130, 78, 9], [84, 94, 7]]
  let g = `<ellipse cx="${CX + 2}" cy="${CY + 12}" rx="40" ry="20" fill="${C.forestFloor}" opacity=".35" filter="url(#soft)"/>`
  list.sort((a, b) => a[1] - b[1])
  for (const [x, y, r] of list) {
    g += shadow(x + 4, y + 2, r * 1.15, r * 0.45, 0.45)
    g += `<path d="M${x - r} ${y} q${-r * 0.1} ${-r * 0.9} ${r * 0.7} ${-r * 1.1} q${r * 0.9} ${-r * 0.1} ${r * 1.3} ${r * 0.9} q${-r * 0.4} ${r * 0.35} ${-r * 2} ${r * 0.2}z" fill="${C.stone}" stroke="${C.stoneDark}" stroke-width="1"/>`
    g += `<path d="M${x - r * 0.3} ${y - r * 1.05} q${r * 0.8} ${r * 0.1} ${r * 1.0} ${r * 1.0}" fill="none" stroke="${C.stoneSide}" stroke-width="${f(r * 0.35)}" opacity=".7"/>`
    g += `<path d="M${x - r * 0.75} ${y - r * 0.4} q${r * 0.2} ${-r * 0.5} ${r * 0.6} ${-r * 0.6}" fill="none" stroke="${C.stoneTop}" stroke-width="1.5" stroke-linecap="round"/>`
  }
  return svg(g + drawTrees([[70, 96, 0.75]]))
}

// ---------------------------------------------------------------------------------------------------------
// Villages, seen from high above at a slight angle: mostly roofs, with a strip of wall in front. Things further
// back (smaller y) are drawn first. (x, y) of a house is the middle of its front edge.

function house(x, y, w, P, red = false) {
  const d = w * 0.62, wallH = w * 0.26
  const roof = red ? P.roofRed : P.roof
  const roofDark = red ? P.roofRedDark : P.roofDark
  const s = `stroke="${P.timberDark}" stroke-width=".7" stroke-linejoin="round"`
  const l = x - w / 2, r = x + w / 2
  let out = shadow(x + w * 0.35, y, w * 0.6, w * 0.22, 0.4)
  out += poly([[l, y], [r, y], [r, y - wallH], [l, y - wallH]], P.wall, s)
  out += `<rect x="${f(x - w * 0.09)}" y="${f(y - wallH * 0.8)}" width="${f(w * 0.18)}" height="${f(wallH * 0.8)}" fill="${P.timberDark}"/>`
  const top = y - wallH
  // back slope, then front slope, ridge in the middle
  out += poly([[l + 1, top - d / 2], [r - 1, top - d / 2], [r - 2, top - d], [l + 2, top - d]], roofDark, s)
  out += poly([[l - 1.5, top + 0.5], [r + 1.5, top + 0.5], [r - 1, top - d / 2], [l + 1, top - d / 2]], roof, s)
  out += `<path d="M${f(l + 1)} ${f(top - d / 2)}H${f(r - 1)}" stroke="${roofDark}" stroke-width="1.3"/>`
  out += `<path d="M${f(l + w * 0.25)} ${f(top - 1)}l1 ${f(-d * 0.4)} M${f(x)} ${f(top - 1)}v${f(-d * 0.4)} M${f(r - w * 0.25)} ${f(top - 1)}l-1 ${f(-d * 0.4)}" stroke="${roofDark}" stroke-width=".6" opacity=".6"/>`
  return out
}

/** A round tower with a cone roof (or battlements); (x, y) is its foot. */
function tower(x, y, rad, h, P, { stone = true, cone = true, flag = false } = {}) {
  const front = stone ? P.stone : P.timber
  const side = stone ? P.stoneSide : P.timberDark
  const s = `stroke="${P.timberDark}" stroke-width=".7"`
  let out = shadow(x + rad, y, rad * 1.4, rad * 0.5, 0.45)
  out += `<rect x="${f(x - rad)}" y="${f(y - h)}" width="${f(rad * 2)}" height="${f(h)}" fill="${front}" ${s}/>`
  out += `<rect x="${f(x + rad * 0.25)}" y="${f(y - h)}" width="${f(rad * 0.75)}" height="${f(h)}" fill="${side}" opacity=".7"/>`
  if (cone) {
    out += poly([[x - rad - 1.5, y - h + 1], [x + rad + 1.5, y - h + 1], [x, y - h - rad * 2]], P.roofRed, s)
    out += poly([[x, y - h - rad * 2], [x + rad + 1.5, y - h + 1], [x + rad * 0.3, y - h + 1]], P.roofRedDark, 'opacity=".75"')
    if (flag) {
      const ty = y - h - rad * 2
      out += `<path d="M${f(x)} ${f(ty)}v-9" stroke="${P.timberDark}" stroke-width=".9"/>`
      out += poly([[x, ty - 9], [x + 8, ty - 7], [x, ty - 5]], P.flag)
    }
  } else {
    out += `<rect x="${f(x - rad - 1)}" y="${f(y - h - 2)}" width="${f(rad * 2 + 2)}" height="3" fill="${P.stoneTop}" ${s}/>`
  }
  return out
}

/** The big hall or keep in the middle of larger villages. */
function hall(x, y, w, P, stone) {
  const d = w * 0.5, wallH = w * 0.42
  const s = `stroke="${P.timberDark}" stroke-width=".8" stroke-linejoin="round"`
  const l = x - w / 2, r = x + w / 2
  const wall = stone ? P.stone : P.wall
  let out = shadow(x + w * 0.35, y, w * 0.65, w * 0.22, 0.45)
  out += poly([[l, y], [r, y], [r, y - wallH], [l, y - wallH]], wall, s)
  out += poly([[r - w * 0.3, y], [r, y], [r, y - wallH], [r - w * 0.3, y - wallH]], stone ? P.stoneSide : P.wallSide, 'opacity=".8"')
  for (let i = 0; i < 3; i++) out += `<rect x="${f(l + w * (0.15 + i * 0.28))}" y="${f(y - wallH * 0.75)}" width="${f(w * 0.1)}" height="${f(wallH * 0.3)}" fill="${P.timberDark}"/>`
  const top = y - wallH
  out += poly([[l + 1, top - d / 2], [r - 1, top - d / 2], [r - 3, top - d], [l + 3, top - d]], P.roofRedDark, s)
  out += poly([[l - 2, top + 0.5], [r + 2, top + 0.5], [r - 1, top - d / 2], [l + 1, top - d / 2]], P.roofRed, s)
  out += `<path d="M${f(l + 1)} ${f(top - d / 2)}H${f(r - 1)}" stroke="${P.roofRedDark}" stroke-width="1.5"/>`
  return out
}

/** Points on an ellipse from one angle to another (degrees, 90 = the front). */
function arc(cx, cy, rx, ry, from, to, step = 5) {
  const list = []
  for (let a = from; a <= to + 0.01; a += step) {
    const t = (a * Math.PI) / 180
    list.push([cx + rx * Math.cos(t), cy + ry * Math.sin(t)])
  }
  return list
}

/** A ring wall in two halves around the houses: the back before them, the front (with a gate gap) after. */
function ringWall(cx, cy, rx, ry, kind, P) {
  const line = list => 'M' + list.map(([x, y]) => `${f(x)} ${f(y)}`).join(' L')
  const draw = list => {
    const d = line(list)
    if (kind === 'fence') {
      return `<path d="${d}" stroke="${P.timberDark}" stroke-width="2.6" fill="none" stroke-linecap="round"/>` +
        `<path d="${d}" stroke="${P.timberLight}" stroke-width="1.2" fill="none" stroke-dasharray="3 2" stroke-linecap="round"/>`
    }
    if (kind === 'palisade') {
      return `<path d="${d}" stroke="${P.timberDark}" stroke-width="5" fill="none" stroke-linecap="round" stroke-linejoin="round" transform="translate(0 1.2)"/>` +
        `<path d="${d}" stroke="${P.timber}" stroke-width="3.4" fill="none" stroke-linecap="round" stroke-linejoin="round"/>` +
        `<path d="${d}" stroke="${P.timberLight}" stroke-width="1.6" fill="none" stroke-dasharray="1.6 1.6" transform="translate(0 -1.4)"/>`
    }
    return `<path d="${d}" stroke="${P.stoneDark}" stroke-width="8" fill="none" stroke-linejoin="round" transform="translate(0 2)"/>` +
      `<path d="${d}" stroke="${P.stoneSide}" stroke-width="6.5" fill="none" stroke-linejoin="round" transform="translate(0 1.5)"/>` +
      `<path d="${d}" stroke="${P.stoneTop}" stroke-width="4.5" fill="none" stroke-linejoin="round" transform="translate(0 -1)"/>` +
      `<path d="${d}" stroke="${P.stoneDark}" stroke-width="4.5" fill="none" stroke-dasharray="2 2.2" opacity=".4" transform="translate(0 -2.5)"/>`
  }
  return {
    back: draw(arc(cx, cy, rx, ry, 180, 360)) + draw(arc(cx, cy, rx, ry, 0, 2)),
    front: draw(arc(cx, cy, rx, ry, 0, 78)) + draw(arc(cx, cy, rx, ry, 102, 180)),
  }
}

// Tiers grow from two huts in a clearing to a walled town with a keep. Coordinates are around the centre.
const TIERS = [
  { clearing: [24, 15], houses: [[-8, -2, 15], [10, 6, 14]], trees: [[-30, 2], [28, -8], [22, 18]] },
  { clearing: [30, 18], houses: [[-14, -4, 14], [8, -8, 14], [-2, 10, 14]], fields: [[22, 8]], wall: ['fence', 32, 20], trees: [[-38, 6], [36, -10]] },
  { clearing: [36, 22], houses: [[-18, -6, 13], [4, -10, 13], [20, 2, 13], [-10, 12, 13]], wall: ['palisade', 38, 24], trees: [[-46, 4], [44, -4], [40, 22]] },
  { clearing: [42, 26], houses: [[-24, -4, 12], [22, -6, 12], [-16, 14, 12], [18, 15, 12], [-4, -15, 11]], hall: [0, 4, 22, false], wall: ['palisade', 44, 28], towers: [[-44, 0, 3.5, 13, false], [44, 0, 3.5, 13, false]], trees: [[-54, 10], [52, 14]] },
  { clearing: [46, 29], houses: [[-28, -2, 12], [28, -4, 12], [-20, 16, 12], [20, 17, 12], [-12, -17, 11], [12, -18, 11]], hall: [0, 4, 26, true], wall: ['stone', 47, 30], towers: [[-47, 0, 4.5, 15], [47, 0, 4.5, 15], [-20, 27, 4, 13], [20, 27, 4, 13]], red: 0.35 },
  { clearing: [50, 31], houses: [[-32, -2, 11], [32, -2, 11], [-24, 17, 11], [24, 18, 11], [-16, -18, 11], [16, -19, 11], [-38, 12, 10]], hall: [-4, 6, 26, true], keep: [14, 2, 6, 24], wall: ['stone', 51, 32], towers: [[-51, 0, 5, 17], [51, 0, 5, 17], [-24, 29, 4.5, 15], [24, 29, 4.5, 15], [0, -32, 4.5, 14]], red: 0.5 },
  { clearing: [54, 33], houses: [[-36, -2, 11], [36, -1, 11], [-28, 18, 11], [28, 19, 11], [-20, -19, 10], [20, -20, 10], [-42, 12, 10], [42, 13, 10], [0, 21, 10]], hall: [-8, 6, 26, true], keep: [12, 2, 7, 28, true], wall: ['stone', 55, 34], towers: [[-55, 0, 5.5, 19], [55, 0, 5.5, 19], [-27, 31, 5, 16], [27, 31, 5, 16], [-30, -29, 5, 15], [30, -29, 5, 15]], red: 0.65 },
]

function village(tier, P) {
  seed = 503 + tier * 17
  const T = TIERS[tier]
  const cx = CX, cy = CY + 4
  let g = `<ellipse cx="${cx + 3}" cy="${cy + 4}" rx="${T.clearing[0] + 6}" ry="${T.clearing[1] + 5}" fill="#0c1404" opacity=".3" filter="url(#soft)"/>`
  // Unowned villages are loose huts on trampled ground: a faint patch and no fence until they have stone walls.
  const wild = P === PALETTES.barbarian
  g += wild
    ? `<path d="${blob(cx, cy, T.clearing[0], T.clearing[1], 0.2)}" fill="${P.clearing}" opacity=".5" filter="url(#soft)"/>`
    : `<path d="${blob(cx, cy, T.clearing[0], T.clearing[1], 0.12)}" fill="${P.clearing}" stroke="${P.clearingEdge}" stroke-width="1.6"/>`
  g += `<path d="M${cx} ${cy + T.clearing[1] + 2} q-3 ${-T.clearing[1] * 0.6} 0 ${-T.clearing[1] - 2}" stroke="${P.path}" stroke-width="3.5" fill="none" opacity=".85"/>`
  for (const [dx, dy] of T.fields ?? []) {
    g += `<g transform="translate(${cx + dx} ${cy + dy}) skewX(-18)"><rect x="-6" y="-4" width="12" height="8" fill="${P.field}" stroke="${P.fieldLine}" stroke-width=".6"/>` +
      `<path d="M-6 -1.5h12M-6 1.5h12" stroke="${P.fieldLine}" stroke-width=".6"/></g>`
  }
  const wall = T.wall && !(wild && T.wall[0] !== 'stone') ? ringWall(cx, cy, T.wall[1], T.wall[2], T.wall[0], P) : null
  if (wall) g += wall.back
  const items = []
  for (const [dx, dy, w] of T.houses) items.push([cy + dy, house(cx + dx, cy + dy, w, P, rnd() < (T.red ?? 0))])
  if (T.hall) items.push([cy + T.hall[1], hall(cx + T.hall[0], cy + T.hall[1], T.hall[2], P, T.hall[3])])
  if (T.keep) items.push([cy + T.keep[1], tower(cx + T.keep[0], cy + T.keep[1], T.keep[2], T.keep[3], P, { flag: T.keep[4] })])
  const frontLimit = cy + (T.wall?.[2] ?? 99) - 4
  const towers = (wild && !wall ? [] : T.towers ?? []).map(([dx, dy, rad, h, stone = true]) => [cy + dy, tower(cx + dx, cy + dy, rad, h, P, { stone, cone: true })])
  items.push(...towers.filter(([y]) => y <= frontLimit))
  items.sort((a, b) => a[0] - b[0])
  for (const [, s] of items) g += s
  if (wall) g += wall.front
  for (const [y, s] of towers) if (y > frontLimit) g += s
  // A few trees around open villages, like in a clearing at the edge of a wood.
  g += drawTrees((T.trees ?? []).map(([dx, dy]) => [cx + dx, cy + dy, 0.75 + rnd() * 0.2]))
  // Drawn a little larger than the shapes above, so even a small village is easy to spot and to click.
  return svg(`<g transform="translate(${cx} ${cy}) scale(${VILLAGE_SCALE[tier]}) translate(${-cx} ${-cy})">${g}</g>`)
}

writeFileSync(join(OUT, 'ground.svg'), ground())
for (let v = 0; v < 3; v++) writeFileSync(join(OUT, `forest-${v + 1}.svg`), forest(v))
for (let v = 0; v < 3; v++) writeFileSync(join(OUT, `grove-${v + 1}.svg`), grove(v))
for (let v = 0; v < 2; v++) writeFileSync(join(OUT, `lake-${v + 1}.svg`), lake(v))
for (let v = 0; v < 2; v++) writeFileSync(join(OUT, `rocks-${v + 1}.svg`), rocks(v))
for (let t = 0; t < 7; t++) {
  writeFileSync(join(OUT, `village-${t + 1}.svg`), village(t, PALETTES.player))
  writeFileSync(join(OUT, `barbarian-${t + 1}.svg`), village(t, PALETTES.barbarian))
}
console.log('map art written to', OUT)
