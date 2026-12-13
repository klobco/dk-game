// Draws the village scene art of the default skin: the ground, the walls and one picture per building.
// Original artwork made from simple shapes. Run `node scripts/scene-art.mjs` after changing it; the SVG files in
// public/skins/default/scene/ are generated and referenced by key in the skin manifest (scene.*).
//
// Building pictures share one canvas (240 x 200) with the building standing on the point (120, 182), so the
// client can place every picture by that point. Ground and walls share the scene canvas (1200 x 780).
import { writeFileSync, mkdirSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'

const OUT = join(dirname(fileURLToPath(import.meta.url)), '../public/skins/default/scene')
mkdirSync(OUT, { recursive: true })

// Pseudo random numbers with a fixed seed, so the art is the same on every run.
let seed = 7
const rnd = () => ((seed = (seed * 16807) % 2147483647) / 2147483647)
const pick = arr => arr[Math.floor(rnd() * arr.length)]
const f = n => Math.round(n * 10) / 10
const pts = list => list.map(([x, y]) => `${f(x)},${f(y)}`).join(' ')
const poly = (list, fill, extra = '') => `<polygon points="${pts(list)}" fill="${fill}" ${extra}/>`

// Oblique projection: depth goes up and to the right.
const DX = 0.62
const DY = -0.4

const C = {
  outline: '#3b2614',
  plaster: '#efe2c4', plasterSide: '#cdb98f',
  timber: '#6b4426', timberDark: '#4a2d17',
  stone: '#bdb5a6', stoneSide: '#918878', stoneTop: '#d6cfc1', stoneDark: '#7a7265',
  wood: '#9a6a3c', woodSide: '#744b27', woodTop: '#b48250',
  roofRed: '#b24a2c', roofRedDark: '#7e2f1b', roofRedLight: '#c9603c',
  thatch: '#d4ad57', thatchDark: '#9e7a2f', thatchLight: '#e6c574',
  slate: '#5f6b78', slateDark: '#434c57', slateLight: '#77838f',
  shingle: '#7d5a3a', shingleDark: '#58391f', shingleLight: '#93704d',
  window: '#2c2118', glow: '#ffb54a',
}

const svg = (w, h, body, defs = '') =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}" width="${w}" height="${h}">` +
  `<defs><filter id="blur" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="3"/></filter>${defs}</defs>` +
  `${body}</svg>\n`

function shadow(cx, cy, rx, ry, opacity = 0.28) {
  return `<ellipse cx="${f(cx)}" cy="${f(cy)}" rx="${f(rx)}" ry="${f(ry)}" fill="#1d2a0f" opacity="${opacity}" filter="url(#blur)"/>`
}

/** A box standing on (x, y) = its front bottom left corner. */
function box({ x, y, w, d, h, front, side, top = null, stroke = C.outline }) {
  const ox = d * DX
  const oy = d * DY
  const s = `stroke="${stroke}" stroke-width="1.2" stroke-linejoin="round"`
  let out = poly([[x + w, y], [x + w + ox, y + oy], [x + w + ox, y + oy - h], [x + w, y - h]], side, s)
  out += poly([[x, y], [x + w, y], [x + w, y - h], [x, y - h]], front, s)
  if (top) out += poly([[x, y - h], [x + w, y - h], [x + w + ox, y - h + oy], [x + ox, y - h + oy]], top, s)
  return out
}

/** A gable roof on top of a box; the ridge runs from left to right. */
function gableRoof({ x, y, w, d, h, rh, roof, dark, light, gable, o = 5, lines = 4 }) {
  const ox = d * DX
  const oy = d * DY
  const t = y - h
  const s = `stroke="${C.outline}" stroke-width="1.2" stroke-linejoin="round"`
  const eL = [x - o, t + 3]
  const eR = [x + w + o, t + 3]
  const rL = [x - o + ox / 2, t + oy / 2 - rh]
  const rR = [x + w + o + ox / 2, t + oy / 2 - rh]
  const bR = [x + w + o + ox, t + oy + 3]
  let out = poly([[x + w, t], [x + w + ox, t + oy], [x + w + ox / 2, t + oy / 2 - rh + 2]], gable, s)
  // the roof's right edge, seen from the side
  out += poly([eR, rR, bR, [bR[0] - 3, bR[1] + 4], [rR[0] - 2, rR[1] + 5], [eR[0] - 3, eR[1] + 4]], dark, s)
  out += poly([eL, eR, rR, rL], roof, s)
  for (let i = 1; i <= lines; i++) {
    const k = i / (lines + 1)
    const a = [eL[0] + (rL[0] - eL[0]) * k, eL[1] + (rL[1] - eL[1]) * k]
    const b = [eR[0] + (rR[0] - eR[0]) * k, eR[1] + (rR[1] - eR[1]) * k]
    out += `<line x1="${f(a[0])}" y1="${f(a[1])}" x2="${f(b[0])}" y2="${f(b[1])}" stroke="${dark}" stroke-width="1" opacity=".7"/>`
  }
  out += `<line x1="${f(rL[0])}" y1="${f(rL[1])}" x2="${f(rR[0])}" y2="${f(rR[1])}" stroke="${light}" stroke-width="2.4" stroke-linecap="round"/>`
  return out
}

/** A round tower standing on (cx, y). */
function tower({ cx, y, r, h, body = C.stone, dark = C.stoneSide, roof = C.roofRed, roofDark = C.roofRedDark, rh = 30, crenel = false, id = 't' }) {
  const g = `<linearGradient id="${id}" x1="0" x2="1"><stop offset="0" stop-color="${body}"/><stop offset=".55" stop-color="${body}"/><stop offset="1" stop-color="${dark}"/></linearGradient>`
  let out = `<defs>${g}</defs>`
  out += `<path d="M${cx - r} ${y - h} V${y} A${r} ${r * 0.4} 0 0 0 ${cx + r} ${y} V${y - h} Z" fill="url(#${id})" stroke="${C.outline}" stroke-width="1.2"/>`
  // stone courses
  for (let yy = y - 10; yy > y - h + 4; yy -= 10) {
    out += `<path d="M${cx - r} ${yy} A${r} ${r * 0.4} 0 0 0 ${cx + r} ${yy}" fill="none" stroke="${C.stoneDark}" stroke-width=".7" opacity=".6"/>`
  }
  out += `<rect x="${cx - 2.5}" y="${y - h * 0.62}" width="5" height="9" rx="2.5" fill="${C.window}"/>`
  if (crenel) {
    out += `<ellipse cx="${cx}" cy="${y - h}" rx="${r + 2}" ry="${(r + 2) * 0.4}" fill="${C.stoneTop}" stroke="${C.outline}" stroke-width="1.2"/>`
    for (let i = 0; i < 4; i++) {
      const xx = cx - r + 1 + i * (2 * r / 3.4)
      out += `<rect x="${f(xx)}" y="${f(y - h - 6)}" width="${f(r / 2.4)}" height="7" fill="${C.stone}" stroke="${C.outline}" stroke-width="1"/>`
    }
  } else {
    out += `<path d="M${cx - r - 4} ${y - h + 2} L${cx} ${y - h - rh} L${cx + r + 4} ${y - h + 2} A${r + 4} ${(r + 4) * 0.4} 0 0 1 ${cx - r - 4} ${y - h + 2} Z" fill="${roof}" stroke="${C.outline}" stroke-width="1.2"/>`
    out += `<path d="M${cx} ${y - h - rh} L${cx + r + 4} ${y - h + 2} A${r + 4} ${(r + 4) * 0.4} 0 0 1 ${cx + 2} ${y - h + 5.5} Z" fill="${roofDark}" opacity=".85"/>`
  }
  return out
}

function door(x, y, w, h, color = C.timberDark) {
  return `<path d="M${x} ${y} V${y - h + w / 2} A${w / 2} ${w / 2} 0 0 1 ${x + w} ${y - h + w / 2} V${y} Z" fill="${color}" stroke="${C.outline}" stroke-width="1"/>` +
    `<line x1="${x + w / 2}" y1="${y - h + 2}" x2="${x + w / 2}" y2="${y}" stroke="${C.outline}" stroke-width=".6" opacity=".6"/>`
}
function win(x, y, w = 7, h = 8, lit = false) {
  return `<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${lit ? C.glow : C.window}" stroke="${C.timber}" stroke-width="1.4"/>` +
    `<line x1="${x + w / 2}" y1="${y}" x2="${x + w / 2}" y2="${y + h}" stroke="${C.timber}" stroke-width=".8"/>`
}
function flag(x, y, color, h = 30, anim = true) {
  const wave = anim
    ? `<animate attributeName="d" dur="2.4s" repeatCount="indefinite" values="M${x} ${y - h} q8 -4 16 0 t16 0 v12 q-8 4 -16 0 t-16 0 z;M${x} ${y - h} q8 4 16 0 t16 0 v12 q-8 -4 -16 0 t-16 0 z;M${x} ${y - h} q8 -4 16 0 t16 0 v12 q-8 4 -16 0 t-16 0 z"/>`
    : ''
  return `<line x1="${x}" y1="${y}" x2="${x}" y2="${y - h - 3}" stroke="${C.timberDark}" stroke-width="2"/>` +
    `<path d="M${x} ${y - h} q8 -4 16 0 t16 0 v12 q-8 4 -16 0 t-16 0 z" fill="${color}" stroke="${C.outline}" stroke-width=".8">${wave}</path>`
}
function barrel(x, y, s = 1) {
  return `<g transform="translate(${x} ${y}) scale(${s})"><path d="M-6 0 Q-8 -8 -6 -16 H6 Q8 -8 6 0 Z" fill="#8a5a2e" stroke="${C.outline}" stroke-width="1"/>` +
    `<line x1="-7" y1="-4" x2="7" y2="-4" stroke="#4a3220" stroke-width="1.4"/><line x1="-7" y1="-12" x2="7" y2="-12" stroke="#4a3220" stroke-width="1.4"/>` +
    `<ellipse cx="0" cy="-16" rx="6" ry="2" fill="#a87443" stroke="${C.outline}" stroke-width=".8"/></g>`
}
function crate(x, y, s = 10) {
  return box({ x, y, w: s, d: s, h: s, front: '#b07d45', side: '#8a5d30', top: '#c8965c' }) +
    `<path d="M${x} ${y} L${x + s} ${y - s} M${x} ${y - s} L${x + s} ${y}" stroke="#6b4426" stroke-width=".8"/>`
}
function sack(x, y, color = '#d9c79c') {
  return `<path d="M${x - 6} ${y} Q${x - 8} ${y - 9} ${x - 3} ${y - 12} L${x} ${y - 15} L${x + 3} ${y - 12} Q${x + 8} ${y - 9} ${x + 6} ${y} Z" fill="${color}" stroke="${C.outline}" stroke-width="1"/>`
}
function logPile(x, y, n = 3) {
  let out = ''
  const rows = [[0, 0], [9, 0], [18, 0], [4.5, -8], [13.5, -8], [9, -16]].slice(0, n === 3 ? 6 : n)
  for (const [dx, dy] of rows) {
    out += `<rect x="${x + dx - 24}" y="${y + dy - 8}" width="24" height="8" rx="2" fill="#8d5f33" stroke="${C.outline}" stroke-width=".9"/>` +
      `<circle cx="${x + dx}" cy="${y + dy - 4}" r="4.3" fill="#d9b27a" stroke="${C.outline}" stroke-width=".9"/>` +
      `<circle cx="${x + dx}" cy="${y + dy - 4}" r="1.6" fill="none" stroke="#a5794a" stroke-width=".7"/>`
  }
  return out
}
function fence(x1, y1, x2, y2, posts = 6) {
  let out = `<line x1="${x1}" y1="${y1 - 7}" x2="${x2}" y2="${y2 - 7}" stroke="${C.woodSide}" stroke-width="2"/>` +
    `<line x1="${x1}" y1="${y1 - 3}" x2="${x2}" y2="${y2 - 3}" stroke="${C.woodSide}" stroke-width="2"/>`
  for (let i = 0; i <= posts; i++) {
    const x = x1 + (x2 - x1) * i / posts
    const y = y1 + (y2 - y1) * i / posts
    out += `<rect x="${f(x - 1.5)}" y="${f(y - 11)}" width="3" height="12" fill="${C.wood}" stroke="${C.outline}" stroke-width=".6"/>`
  }
  return out
}
function smoke(x, y) {
  let out = ''
  for (let i = 0; i < 3; i++) {
    out += `<circle cx="${x}" cy="${y}" r="4" fill="#d8d4cc" opacity="0">` +
      `<animate attributeName="cy" from="${y}" to="${y - 40}" dur="4.5s" begin="${i * 1.5}s" repeatCount="indefinite"/>` +
      `<animate attributeName="cx" from="${x}" to="${x + 12}" dur="4.5s" begin="${i * 1.5}s" repeatCount="indefinite"/>` +
      `<animate attributeName="r" from="3" to="10" dur="4.5s" begin="${i * 1.5}s" repeatCount="indefinite"/>` +
      `<animate attributeName="opacity" values="0;.75;0" dur="4.5s" begin="${i * 1.5}s" repeatCount="indefinite"/></circle>`
  }
  return out
}
function tree(x, y, s = 1, kind = 'leaf') {
  if (kind === 'pine') {
    const g = pick(['#2f5a2a', '#36652e', '#2a4f27'])
    return shadow(x + 8 * s, y, 13 * s, 5 * s, 0.3) +
      `<rect x="${f(x - 2 * s)}" y="${f(y - 8 * s)}" width="${f(4 * s)}" height="${f(9 * s)}" fill="#5b3a1e"/>` +
      poly([[x - 14 * s, y - 7 * s], [x + 14 * s, y - 7 * s], [x, y - 30 * s]], g, `stroke="#1f3a1c" stroke-width=".8"`) +
      poly([[x - 11 * s, y - 19 * s], [x + 11 * s, y - 19 * s], [x, y - 40 * s]], g, `stroke="#1f3a1c" stroke-width=".8"`) +
      poly([[x - 7 * s, y - 30 * s], [x + 7 * s, y - 30 * s], [x, y - 48 * s]], '#46773a', `stroke="#1f3a1c" stroke-width=".8"`)
  }
  const g1 = pick(['#3f6e2d', '#467a33', '#3a672b', '#4b7f35'])
  return shadow(x + 9 * s, y, 15 * s, 5.5 * s, 0.3) +
    `<rect x="${f(x - 2.2 * s)}" y="${f(y - 14 * s)}" width="${f(4.4 * s)}" height="${f(14 * s)}" fill="#5b3a1e"/>` +
    `<circle cx="${f(x - 6 * s)}" cy="${f(y - 20 * s)}" r="${f(10 * s)}" fill="${g1}" stroke="#25451c" stroke-width=".8"/>` +
    `<circle cx="${f(x + 6 * s)}" cy="${f(y - 21 * s)}" r="${f(10 * s)}" fill="${g1}" stroke="#25451c" stroke-width=".8"/>` +
    `<circle cx="${f(x)}" cy="${f(y - 30 * s)}" r="${f(11 * s)}" fill="${g1}" stroke="#25451c" stroke-width=".8"/>` +
    `<circle cx="${f(x - 3 * s)}" cy="${f(y - 33 * s)}" r="${f(5 * s)}" fill="#6a9c45" opacity=".7"/>` +
    `<circle cx="${f(x - 9 * s)}" cy="${f(y - 23 * s)}" r="${f(4 * s)}" fill="#6a9c45" opacity=".55"/>`
}
function rock(x, y, s = 1) {
  return shadow(x + 6 * s, y, 14 * s, 4 * s, 0.3) +
    poly([[x - 13 * s, y], [x - 9 * s, y - 11 * s], [x + 1 * s, y - 15 * s], [x + 12 * s, y - 8 * s], [x + 13 * s, y]], '#9b958a', `stroke="#4c463d" stroke-width=".9"`) +
    poly([[x + 1 * s, y - 15 * s], [x + 12 * s, y - 8 * s], [x + 13 * s, y], [x + 3 * s, y]], '#7d776c') +
    poly([[x - 9 * s, y - 11 * s], [x + 1 * s, y - 15 * s], [x - 1 * s, y - 8 * s]], '#b9b3a7')
}

const sprite = (name, body) => writeFileSync(join(OUT, `${name}.svg`), svg(240, 200, body))
const GX = 120
const GY = 182

// --- Buildings ---------------------------------------------------------------------------------------------
// Every building has several pictures, one per stage: a new stage every 5 levels (levels 1-4 = stage 1,
// 5-9 = stage 2, ...), so the village looks richer as it grows. STAGES says how many each building has; it must
// match sceneStage() in app/utils/scene.ts. The files are scene/<key>-<stage>.svg, keys scene.<key>.<stage>.

const ROOFS = {
  thatch: { roof: C.thatch, dark: C.thatchDark, light: C.thatchLight },
  shingle: { roof: C.shingle, dark: C.shingleDark, light: C.shingleLight },
  red: { roof: C.roofRed, dark: C.roofRedDark, light: C.roofRedLight },
  slate: { roof: C.slate, dark: C.slateDark, light: C.slateLight },
}
/** Roofs get better with the stage: thatch, wooden shingles, red tiles, then slate. */
const roofOf = s => ROOFS[s <= 1 ? 'thatch' : s === 2 ? 'shingle' : s <= 4 ? 'red' : 'slate']
const GOLD = '#e0b23a'

function banner(x, y, color = '#a3231a', h = 22) {
  return `<rect x="${x - 1}" y="${y - 2}" width="${14}" height="2.4" fill="${C.timberDark}"/>` +
    `<path d="M${x} ${y} h12 v${h} l-6 -5 l-6 5z" fill="${color}" stroke="${C.outline}" stroke-width=".8"/>` +
    `<path d="M${x + 3} ${y + 6} h6 M${x + 6} ${y + 3} v9" stroke="${GOLD}" stroke-width="1.6"/>`
}
function lantern(x, y) {
  return `<line x1="${x}" y1="${y - 10}" x2="${x}" y2="${y - 4}" stroke="${C.outline}" stroke-width="1"/>` +
    `<rect x="${x - 3}" y="${y - 4}" width="6" height="7" rx="1.5" fill="${C.glow}" stroke="${C.outline}" stroke-width=".8"><animate attributeName="opacity" values="1;.75;1" dur="2.2s" repeatCount="indefinite"/></rect>`
}
function joints(x1, x2, yFrom, yTo, step = 10) {
  let o = ''
  for (let yy = yFrom; yy > yTo; yy -= step) o += `<line x1="${x1}" y1="${yy}" x2="${x2}" y2="${yy}" stroke="${C.stoneDark}" stroke-width=".6" opacity=".55"/>`
  return o
}
function planks(x1, x2, yFrom, h, step = 7, color = C.woodSide) {
  let o = ''
  for (let x = x1 + step; x < x2; x += step) o += `<line x1="${x}" y1="${yFrom}" x2="${x}" y2="${yFrom - h}" stroke="${color}" stroke-width=".8"/>`
  return o
}
function crenels(x, y, w, n) {
  let o = ''
  const step = w / n
  for (let i = 0; i < n; i++) o += `<rect x="${f(x + i * step)}" y="${y - 8}" width="${f(step * 0.6)}" height="8" fill="${C.stone}" stroke="${C.outline}" stroke-width="1"/>`
  return o
}
/** A square tower with a pyramid roof or battlements. */
function squareTower({ x, y, w, d, h, front = C.stone, side = C.stoneSide, top = C.stoneTop, roof = null, rh = 30, stone = true }) {
  let o = box({ x, y, w, d, h, front, side, top: roof ? null : top })
  if (stone) o += joints(x, x + w, y - 10, y - h + 4)
  if (roof) {
    const ox = d * DX
    const oy = d * DY
    const t = y - h
    const apex = [x + w / 2 + ox / 2, t + oy / 2 - rh]
    const s = `stroke="${C.outline}" stroke-width="1.2" stroke-linejoin="round"`
    o += poly([[x + w + 3, t + 2], [x + w + ox + 3, t + oy + 2], apex], roof.dark, s)
    o += poly([[x - 3, t + 2], [x + w + 3, t + 2], apex], roof.roof, s)
  } else {
    o += crenels(x, y - h, w, Math.max(3, Math.round(w / 11)))
  }
  return o
}
/** Little people and animals that make a picture lively. */
function person(x, y, color = '#7a3b22') {
  return `<g transform="translate(${x} ${y})"><path d="M-3 0 v-8 q3 -3 6 0 v8z" fill="${color}" stroke="${C.outline}" stroke-width=".6"/>` +
    `<circle cx="0" cy="-11" r="2.6" fill="#e8c39a" stroke="${C.outline}" stroke-width=".6"/></g>`
}
function horse(x, y, color = '#6e4122') {
  return `<g transform="translate(${x} ${y})"><ellipse cx="0" cy="-12" rx="12" ry="6" fill="${color}" stroke="${C.outline}"/>` +
    `<path d="M9 -15 l7 -10 l5 1 l-3 4 l-4 8z" fill="${color}" stroke="${C.outline}"/>` +
    `<g stroke="#4a2a14" stroke-width="2.4"><line x1="-8" y1="-8" x2="-9" y2="2"/><line x1="-4" y1="-8" x2="-3" y2="2"/><line x1="5" y1="-8" x2="4" y2="2"/><line x1="9" y1="-8" x2="10" y2="2"/></g>` +
    `<path d="M-12 -13 q-6 2 -6 10" stroke="#3a2010" stroke-width="2.4" fill="none"/></g>`
}
function tent(x, y, color = '#d9c79c', w = 34) {
  return poly([[x, y], [x + w / 2, y - w * 0.8], [x + w, y]], color, `stroke="${C.outline}" stroke-width="1"`) +
    poly([[x + w / 2, y - w * 0.8], [x + w, y], [x + w + 14, y - 9], [x + w / 2 + 14, y - w * 0.8 - 9]], '#b9a67a', `stroke="${C.outline}" stroke-width="1"`) +
    poly([[x + w / 2 - 5, y], [x + w / 2, y - 14], [x + w / 2 + 5, y]], '#4a3a24')
}
function dummy(x, y) {
  return `<line x1="${x}" y1="${y - 2}" x2="${x}" y2="${y - 30}" stroke="${C.timberDark}" stroke-width="3"/>` +
    `<line x1="${x - 10}" y1="${y - 22}" x2="${x + 10}" y2="${y - 22}" stroke="${C.timberDark}" stroke-width="3"/>` +
    `<circle cx="${x}" cy="${y - 34}" r="5" fill="#d9c79c" stroke="${C.outline}"/>`
}
function target(x, y) {
  return `<line x1="${x - 6}" y1="${y}" x2="${x}" y2="${y - 26}" stroke="${C.timberDark}" stroke-width="2"/><line x1="${x + 6}" y1="${y}" x2="${x}" y2="${y - 26}" stroke="${C.timberDark}" stroke-width="2"/>` +
    `<circle cx="${x}" cy="${y - 24}" r="10" fill="#f1e6cc" stroke="${C.outline}"/><circle cx="${x}" cy="${y - 24}" r="6.5" fill="#b8382a"/><circle cx="${x}" cy="${y - 24}" r="3" fill="#f1e6cc"/>`
}
function spears(x, y) {
  return `<g stroke="#5b3a1e" stroke-width="1.6"><line x1="${x}" y1="${y - 2}" x2="${x + 6}" y2="${y - 40}"/><line x1="${x + 6}" y1="${y - 2}" x2="${x + 12}" y2="${y - 40}"/><line x1="${x + 12}" y1="${y - 2}" x2="${x + 18}" y2="${y - 40}"/></g>` +
    `<g fill="#cfd4d8" stroke="${C.outline}" stroke-width=".6"><path d="M${x + 6} ${y - 40} l-2 -7 l4 0z"/><path d="M${x + 12} ${y - 40} l-2 -7 l4 0z"/><path d="M${x + 18} ${y - 40} l-2 -7 l4 0z"/></g>` +
    `<line x1="${x - 4}" y1="${y - 20}" x2="${x + 22}" y2="${y - 24}" stroke="${C.timberDark}" stroke-width="2.4"/>`
}
function well(x, y) {
  return `<ellipse cx="${x}" cy="${y - 10}" rx="12" ry="5" fill="#3a2f24"/>` +
    `<path d="M${x - 12} ${y - 10} v8 a12 5 0 0 0 24 0 v-8 a12 5 0 0 1 -24 0z" fill="${C.stone}" stroke="${C.outline}"/>` +
    `<line x1="${x - 10}" y1="${y - 10}" x2="${x - 10}" y2="${y - 30}" stroke="${C.timberDark}" stroke-width="2"/><line x1="${x + 10}" y1="${y - 10}" x2="${x + 10}" y2="${y - 30}" stroke="${C.timberDark}" stroke-width="2"/>` +
    poly([[x - 15, y - 28], [x, y - 38], [x + 15, y - 28]], C.shingle, `stroke="${C.outline}" stroke-width=".8"`)
}
function cart(x, y, load = '#8d5f33') {
  return `<path d="M${x} ${y - 6} h30 l-3 -10 h-24z" fill="${C.wood}" stroke="${C.outline}"/>` +
    `<path d="M${x + 4} ${y - 16} q11 -10 22 0z" fill="${load}" stroke="${C.outline}" stroke-width=".8"/>` +
    `<circle cx="${x + 8}" cy="${y - 4}" r="5" fill="none" stroke="${C.timberDark}" stroke-width="2"/><circle cx="${x + 23}" cy="${y - 4}" r="5" fill="none" stroke="${C.timberDark}" stroke-width="2"/>` +
    `<line x1="${x + 30}" y1="${y - 8}" x2="${x + 42}" y2="${y - 4}" stroke="${C.timberDark}" stroke-width="2"/>`
}
function waterWheel(cx, cy, r = 18) {
  let spokes = ''
  for (let i = 0; i < 8; i++) {
    const a = i * Math.PI / 4
    spokes += `<line x1="0" y1="0" x2="${f(Math.cos(a) * r)}" y2="${f(Math.sin(a) * r)}" stroke="${C.timberDark}" stroke-width="2"/>` +
      `<rect x="${f(Math.cos(a) * r - 3)}" y="${f(Math.sin(a) * r - 3)}" width="6" height="6" fill="${C.wood}" stroke="${C.outline}" stroke-width=".6"/>`
  }
  return `<ellipse cx="${cx}" cy="${cy + r - 2}" rx="${r + 10}" ry="5" fill="#4f86b5" stroke="#2f5d86"/>` +
    `<g transform="translate(${cx} ${cy})"><g><circle r="${r}" fill="none" stroke="${C.timberDark}" stroke-width="3"/>${spokes}` +
    `<animateTransform attributeName="transform" type="rotate" from="0" to="360" dur="9s" repeatCount="indefinite"/></g>` +
    `<circle r="3" fill="${C.timberDark}"/></g>`
}
function windmill(x, y) {
  const blade = a => `<g transform="rotate(${a})"><rect x="-2" y="-34" width="4" height="34" fill="${C.timberDark}"/><rect x="-7" y="-33" width="9" height="24" fill="#efe2c4" stroke="${C.outline}" stroke-width=".7"/></g>`
  return box({ x: x - 12, y, w: 24, d: 18, h: 44, front: C.plaster, side: C.plasterSide }) +
    poly([[x - 15, y - 44], [x + 15, y - 44], [x + 6, y - 62], [x - 6, y - 62]], C.thatch, `stroke="${C.outline}"`) +
    door(x - 5, y, 10, 14) +
    `<g transform="translate(${x} ${y - 50})"><g>${blade(0)}${blade(90)}${blade(180)}${blade(270)}` +
    `<animateTransform attributeName="transform" type="rotate" from="0" to="360" dur="12s" repeatCount="indefinite"/></g><circle r="3.5" fill="${C.timberDark}"/></g>`
}

const STAGES = { keep: 6, sawmill: 6, quarry: 6, mine: 6, storehouse: 6, granary: 6, barracks: 6, market: 6,
  rampart: 5, stables: 5, smithy: 5, workshop: 4, manor: 1 }

const ART = {}

ART.keep = (s) => {
  let o = shadow(GX + 20, GY - 8, 70 + s * 5, 22)
  if (s === 1) {
    // a wooden hall with a lookout
    o += box({ x: 44, y: GY, w: 78, d: 40, h: 30, front: C.wood, side: C.woodSide }) + planks(44, 122, GY, 30)
    o += gableRoof({ x: 44, y: GY, w: 78, d: 40, h: 30, rh: 22, ...ROOFS.thatch, gable: C.woodSide })
    o += door(76, GY, 16, 20) + win(54, GY - 20) + win(104, GY - 20)
    o += squareTower({ x: 136, y: GY + 4, w: 26, d: 22, h: 70, front: C.wood, side: C.woodSide, roof: ROOFS.thatch, rh: 22, stone: false })
    o += planks(136, 162, GY + 4, 70, 6) + win(145, GY - 50, 6, 8)
    return o + flag(149 + 7, GY - 86 - 9, '#a3231a', 18)
  }
  const hallRoof = s === 2 ? ROOFS.shingle : s <= 4 ? ROOFS.red : ROOFS.slate
  if (s >= 5) o += tower({ cx: 34, y: GY - 12, r: 14, h: 76, roof: C.slate, roofDark: C.slateDark, rh: 30, id: `k${s}a` })
  o += box({ x: 28, y: GY, w: 70, d: 40, h: 34, front: C.stone, side: C.stoneSide }) + joints(28, 98, GY - 10, GY - 30)
  o += gableRoof({ x: 28, y: GY, w: 70, d: 40, h: 34, rh: 22, ...hallRoof, gable: C.stoneSide })
  o += win(40, GY - 24, 7, 8, s >= 6) + win(58, GY - 24) + win(76, GY - 24, 7, 8, s >= 5)
  // main tower, taller with every stage
  const h = s === 2 ? 84 : s === 3 ? 96 : s === 4 ? 104 : s === 5 ? 110 : 116
  const top = GY + 2 - h
  o += box({ x: 92, y: GY + 2, w: 56, d: 46, h, front: C.stone, side: C.stoneSide, top: C.stoneTop })
  o += joints(92, 148, GY - 10, top + 4, 12)
  if (s >= 6) {
    // a slate spire instead of battlements
    o += poly([[89, top + 2], [151, top + 2], [151 + 28.5, top - 16.4], [89 + 28.5, top - 16.4]], C.stoneTop, `stroke="${C.outline}" stroke-width="1"`)
    o += poly([[151, top + 2], [151 + 28.5, top - 16.4], [134, top - 44]], C.slateDark, `stroke="${C.outline}" stroke-width="1.2"`)
    o += poly([[89, top + 2], [151, top + 2], [134, top - 44]], C.slate, `stroke="${C.outline}" stroke-width="1.2"`)
    o += `<line x1="91" y1="${top + 2}" x2="151" y2="${top + 2}" stroke="${GOLD}" stroke-width="2"/>`
    o += flag(134, top - 44, '#a3231a', 18)
  } else {
    for (let i = 0; i < 5; i++) o += `<rect x="${92 + i * 12}" y="${top - 6}" width="7" height="8" fill="${C.stone}" stroke="${C.outline}" stroke-width="1"/>`
    for (let i = 0; i < 4; i++) o += poly([[148 + i * 7.1, top + 2 - i * 4.6], [148 + i * 7.1 + 4.4, top + 2 - i * 4.6 - 2.8], [148 + i * 7.1 + 4.4, top - 6 - i * 4.6 - 2.8], [148 + i * 7.1, top - 6 - i * 4.6]], C.stoneSide, `stroke="${C.outline}" stroke-width="1"`)
    o += flag(120, top - 24, '#a3231a', 22 + s)
    if (s >= 3) o += `<path d="M126 ${top - 21 - s} l4 3 l4 -3 v6 h-8z" fill="#f0c34a" opacity=".9"/>`
  }
  o += door(110, GY + 2, 20, 28) + win(104, GY - 62, 6, 10) + win(130, GY - 62, 6, 10, s >= 4)
  if (h > 96) o += win(117, GY - 88, 6, 10, true)
  if (s >= 5) o += banner(97, GY - 46, '#a3231a', 24) + banner(131, GY - 46, '#a3231a', 24)
  if (s >= 4) o += tower({ cx: 172, y: GY + 6, r: 15, h: 74 + (s - 4) * 6, rh: 34, roof: s >= 5 ? C.slate : C.roofRed, roofDark: s >= 5 ? C.slateDark : C.roofRedDark, id: `k${s}b` })
  if (s >= 6) o += lantern(106, GY - 8) + lantern(134, GY - 8) + flag(172, GY - 120, GOLD, 16)
  return o
}

ART.barracks = (s) => {
  let o = shadow(GX + 14, GY - 8, 80 + s * 4, 20)
  if (s === 1) {
    o += tent(40, GY - 10) + tent(118, GY - 18, '#cdb98a') + tent(86, GY + 4, '#d9c79c', 38)
    o += dummy(30, GY + 4) + spears(178, GY + 2)
    return o + `<circle cx="84" cy="${GY - 6}" r="5" fill="#ff8a2a" opacity=".9"/>` + smoke(84, GY - 12)
  }
  if (s >= 4) o += squareTower({ x: 176, y: GY - 6, w: 24, d: 20, h: 66, roof: s >= 5 ? ROOFS.slate : ROOFS.red, rh: 24 })
  o += fence(18, GY + 2, 18, GY - 30, 3) + fence(18, GY - 30, 50, GY - 42, 3) + dummy(38, GY)
  const stoneBase = s >= 4
  const front = s === 2 ? C.wood : C.plaster
  const side = s === 2 ? C.woodSide : C.plasterSide
  o += box({ x: 60, y: GY, w: 120, d: 46, h: 36, front, side })
  if (s === 2) o += planks(60, 180, GY, 36)
  else {
    o += `<g stroke="${C.timber}" stroke-width="3">` + [60, 90, 120, 150, 180].map(x => `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 36}"/>`).join('') +
      `<line x1="60" y1="${GY - 18}" x2="180" y2="${GY - 18}"/></g>` +
      `<g stroke="${C.timber}" stroke-width="2"><line x1="90" y1="${GY - 18}" x2="120" y2="${GY - 36}"/><line x1="150" y1="${GY - 18}" x2="120" y2="${GY - 36}"/></g>`
  }
  if (stoneBase) o += box({ x: 59, y: GY + 1, w: 122, d: 0, h: 10, front: C.stone, side: C.stoneSide }) + joints(59, 181, GY - 4, GY - 9, 5)
  o += gableRoof({ x: 60, y: GY, w: 120, d: 46, h: 36, rh: 26, ...roofOf(s), gable: side, lines: 5 })
  o += door(112, GY, 16, 18) + win(72, GY - 14, 7, 8, s >= 5) + win(98, GY - 14) + win(136, GY - 14) + win(162, GY - 14, 7, 8, s >= 6)
  if (s >= 3) o += `<path d="M114 ${GY - 30} h12 v6 q0 7 -6 9 q-6 -2 -6 -9z" fill="#a3231a" stroke="${C.outline}"/><path d="M117 ${GY - 27} l6 6 m0 -6 l-6 6" stroke="#f0c34a" stroke-width="1.5"/>`
  o += spears(190, GY)
  if (s >= 5) o += target(212, GY + 6) + banner(64, GY - 34) + banner(164, GY - 34)
  if (s >= 6) o += person(150, GY + 12, '#7a2a1e') + person(160, GY + 14, '#7a2a1e') + person(170, GY + 12, '#7a2a1e') + flag(188, GY - 100, GOLD, 16)
  return o
}

ART.stables = (s) => {
  let o = shadow(GX + 10, GY - 6, 80 + s * 6, 20)
  if (s === 1) {
    o += box({ x: 60, y: GY, w: 70, d: 40, h: 26, front: C.wood, side: C.woodSide }) + planks(60, 130, GY, 26, 8)
    o += gableRoof({ x: 60, y: GY, w: 70, d: 40, h: 26, rh: 18, ...ROOFS.thatch, gable: C.woodSide })
    o += `<rect x="84" y="${GY - 20}" width="22" height="20" fill="#3a2614" stroke="${C.outline}"/>`
    o += fence(136, GY + 4, 210, GY - 20, 4) + horse(176, GY - 4)
    return o + `<path d="M24 ${GY} q10 -18 22 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`
  }
  const w = s === 2 ? 96 : 130
  const front = s >= 4 ? C.plaster : C.wood
  const side = s >= 4 ? C.plasterSide : C.woodSide
  o += box({ x: 30, y: GY, w, d: 48, h: 32 + (s >= 4 ? 8 : 0), front, side })
  const h = 32 + (s >= 4 ? 8 : 0)
  if (s >= 4) o += box({ x: 29, y: GY + 1, w: w + 2, d: 0, h: 12, front: C.stone, side: C.stoneSide }) + joints(29, 31 + w, GY - 5, GY - 11, 6)
  else o += planks(30, 30 + w, GY, h, 8)
  o += gableRoof({ x: 30, y: GY, w, d: 48, h, rh: 26, ...(s <= 3 ? ROOFS.thatch : roofOf(s)), gable: side, lines: 6 })
  const doors = s === 2 ? [44, 80] : [44, 80, 116]
  o += doors.map(x => `<rect x="${x}" y="${GY - 22}" width="22" height="22" fill="#3a2614" stroke="${C.outline}"/>` +
    `<path d="M${x} ${GY - 22} l22 22 m0 -22 l-22 22" stroke="${C.wood}" stroke-width="2"/>` +
    `<rect x="${x}" y="${GY - 22}" width="22" height="9" fill="#3a2614" stroke="${C.outline}"/>` +
    `<path d="M${x + 4} ${GY - 15} q7 -9 14 0" fill="#7a4a24"/>`).join('')
  if (s >= 4) o += win(52, GY - 34) + win(92, GY - 34, 7, 8, true) + win(128, GY - 34)
  if (s >= 5) {
    // a cupola on the ridge
    o += box({ x: 88, y: GY - h - 22, w: 14, d: 10, h: 14, front: C.plaster, side: C.plasterSide })
    o += poly([[85, GY - h - 36], [105, GY - h - 36], [98, GY - h - 52]], C.slate, `stroke="${C.outline}"`)
    o += `<path d="M98 ${GY - h - 52} v-8 l6 2 l-6 2" stroke="${C.outline}" fill="${GOLD}"/>`
  }
  o += fence(160, GY + 4, 222, GY - 18, 4) + horse(190, GY - 6)
  if (s >= 3) o += horse(206, GY + 8, '#3d2a1c')
  if (s >= 5) o += horse(176, GY + 12, '#e7dcc6')
  return o + `<path d="M14 ${GY} q10 -18 22 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`
}

ART.workshop = (s) => {
  let o = shadow(GX + 10, GY - 6, 90 + s * 4, 20)
  const roof = s === 1 ? ROOFS.thatch : s === 2 ? ROOFS.shingle : s === 3 ? ROOFS.red : ROOFS.slate
  o += poly([[40, GY - 2], [140, GY - 2], [140 + 31, GY - 22], [40 + 31, GY - 22]], '#8c6a42')
  o += poly([[40 + 31, GY - 22], [140 + 31, GY - 22], [140 + 31, GY - 62], [40 + 31, GY - 62]], s >= 3 ? C.stoneSide : C.woodSide, `stroke="${C.outline}"`)
  if (s >= 3) o += joints(71, 171, GY - 30, GY - 60)
  o += `<rect x="38" y="${GY - 42}" width="5" height="42" fill="${C.wood}" stroke="${C.outline}"/><rect x="137" y="${GY - 42}" width="5" height="42" fill="${C.wood}" stroke="${C.outline}"/>`
  o += gableRoof({ x: 40, y: GY, w: 100, d: 50, h: 42, rh: 22, ...roof, gable: C.woodSide, lines: 4 })
  if (s === 1) {
    o += `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="60" y1="${GY - 8}" x2="118" y2="${GY - 8}"/><line x1="70" y1="${GY - 8}" x2="88" y2="${GY - 28}"/></g>`
  } else if (s === 2) {
    o += `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="60" y1="${GY - 8}" x2="118" y2="${GY - 8}"/><line x1="70" y1="${GY - 8}" x2="88" y2="${GY - 34}"/><line x1="108" y1="${GY - 8}" x2="88" y2="${GY - 34}"/><line x1="88" y1="${GY - 34}" x2="64" y2="${GY - 26}"/></g>`
    o += `<circle cx="68" cy="${GY - 6}" r="6" fill="none" stroke="${C.timberDark}" stroke-width="2.4"/><circle cx="110" cy="${GY - 6}" r="6" fill="none" stroke="${C.timberDark}" stroke-width="2.4"/>`
  } else {
    // a finished ram under a roof
    o += box({ x: 58, y: GY - 6, w: 60, d: 24, h: 16, front: C.wood, side: C.woodSide })
    o += poly([[56, GY - 22], [120, GY - 22], [120 + 15, GY - 32], [56 + 15, GY - 32]], C.shingle, `stroke="${C.outline}"`)
    o += `<rect x="44" y="${GY - 16}" width="90" height="7" rx="3" fill="#6b4426" stroke="${C.outline}"/><path d="M44 ${GY - 16} h-6 v7 h6" fill="#7d8188" stroke="${C.outline}"/>`
    o += [64, 84, 104].map(x => `<circle cx="${x}" cy="${GY - 4}" r="6" fill="#5b3a1e" stroke="${C.outline}"/>`).join('')
  }
  if (s < 4) o += logPile(196, GY + 4, 6)
  if (s >= 4) {
    // a trebuchet beside the shed
    o += `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="168" y1="${GY - 2}" x2="186" y2="${GY - 60}"/><line x1="204" y1="${GY - 2}" x2="186" y2="${GY - 60}"/><line x1="166" y1="${GY - 2}" x2="206" y2="${GY - 2}"/></g>`
    o += `<line x1="150" y1="${GY - 86}" x2="210" y2="${GY - 46}" stroke="#5b3a1e" stroke-width="3.4" stroke-linecap="round"/>`
    o += `<rect x="202" y="${GY - 46}" width="14" height="14" fill="#7d8188" stroke="${C.outline}"/>`
    o += flag(150, GY - 86, '#a3231a', 14)
  } else {
    o += `<circle cx="160" cy="${GY - 6}" r="9" fill="none" stroke="#5b3a1e" stroke-width="3"/><line x1="151" y1="${GY - 6}" x2="169" y2="${GY - 6}" stroke="#5b3a1e" stroke-width="1.5"/><line x1="160" y1="${GY - 15}" x2="160" y2="${GY + 3}" stroke="#5b3a1e" stroke-width="1.5"/>`
  }
  return o
}

ART.smithy = (s) => {
  let o = shadow(GX + 12, GY - 6, 70 + s * 6, 18)
  const anvil = (x) => `<path d="M${x} ${GY - 14} h22 l-4 5 h-4 v5 h4 v4 h-14 v-4 h4 v-5 h-4 z" fill="#4a4d52" stroke="${C.outline}"/><rect x="${x + 2}" y="${GY - 2}" width="14" height="4" fill="${C.woodSide}"/>`
  if (s === 1) {
    // an open forge under a lean-to
    o += `<rect x="62" y="${GY - 40}" width="4" height="40" fill="${C.wood}" stroke="${C.outline}"/><rect x="130" y="${GY - 40}" width="4" height="40" fill="${C.wood}" stroke="${C.outline}"/>`
    o += poly([[56, GY - 38], [140, GY - 38], [140 + 18, GY - 52], [56 + 18, GY - 52]], C.thatch, `stroke="${C.outline}"`)
    o += box({ x: 74, y: GY, w: 26, d: 16, h: 16, front: C.stone, side: C.stoneSide, top: '#3a342d' })
    o += `<ellipse cx="92" cy="${GY - 20}" rx="7" ry="2.5" fill="#ff7a2a"><animate attributeName="opacity" values="1;.6;1" dur="1.3s" repeatCount="indefinite"/></ellipse>`
    return o + smoke(92, GY - 26) + anvil(106) + barrel(44, GY + 2)
  }
  const w = s === 2 ? 76 : 92
  o += box({ x: 52, y: GY, w, d: 44, h: 40, front: C.stone, side: C.stoneSide }) + joints(52, 52 + w, GY - 10, GY - 40)
  o += gableRoof({ x: 52, y: GY, w, d: 44, h: 40, rh: 22, ...(s === 2 ? ROOFS.shingle : s <= 3 ? ROOFS.slate : s === 4 ? ROOFS.red : ROOFS.slate), gable: C.stoneSide })
  o += box({ x: 52 + w - 24, y: GY - 58, w: 12, d: 10, h: 30, front: C.stoneDark, side: '#615a50', top: '#3a342d' }) + smoke(52 + w - 16, GY - 92)
  if (s >= 4) o += box({ x: 64, y: GY - 58, w: 12, d: 10, h: 26, front: C.stoneDark, side: '#615a50', top: '#3a342d' }) + smoke(72, GY - 88)
  o += `<path d="M70 ${GY} V${GY - 18} a10 10 0 0 1 20 0 V${GY}z" fill="${C.glow}" stroke="${C.outline}"/>`
  o += `<path d="M74 ${GY} V${GY - 14} a6 6 0 0 1 12 0 V${GY}z" fill="#ff7a2a"><animate attributeName="opacity" values="1;.6;1" dur="1.3s" repeatCount="indefinite"/></path>`
  o += win(108, GY - 26, 7, 8, s >= 5)
  o += anvil(160) + barrel(30, GY + 2) + `<path d="M186 ${GY - 22} l10 -6 l2 3 l-10 6z" fill="#5b3a1e"/>`
  if (s >= 3) {
    // weapon rack
    o += `<rect x="186" y="${GY - 34}" width="30" height="3" fill="${C.timberDark}"/><rect x="188" y="${GY - 34}" width="3" height="34" fill="${C.timberDark}"/><rect x="212" y="${GY - 34}" width="3" height="34" fill="${C.timberDark}"/>`
    o += `<g stroke="#cfd4d8" stroke-width="2"><line x1="195" y1="${GY - 4}" x2="195" y2="${GY - 30}"/><line x1="201" y1="${GY - 4}" x2="201" y2="${GY - 30}"/><line x1="207" y1="${GY - 4}" x2="207" y2="${GY - 30}"/></g>`
  }
  if (s >= 5) o += `<path d="M116 ${GY - 8} l12 -6 v10 z" fill="#7a4a24" stroke="${C.outline}"/>` + banner(124, GY - 36, '#3a5f99', 20) + person(150, GY + 10, '#4a4d52')
  return o
}

ART.market = (s) => {
  let o = shadow(GX + 8, GY - 6, 70 + s * 6, 22)
  const stall = (x, y, c1, c2) => {
    let t = box({ x, y, w: 46, d: 26, h: 14, front: C.wood, side: C.woodSide, top: '#c49b62' })
    t += `<rect x="${x + 1}" y="${y - 40}" width="3" height="40" fill="${C.timberDark}"/><rect x="${x + 42}" y="${y - 40}" width="3" height="40" fill="${C.timberDark}"/>`
    for (let i = 0; i < 6; i++) {
      t += poly([[x - 4 + i * 9, y - 36], [x + 5 + i * 9, y - 36], [x + 5 + i * 9 + 16, y - 50], [x - 4 + i * 9 + 16, y - 50]], i % 2 ? c2 : c1, `stroke="${C.outline}" stroke-width=".6"`)
      t += `<path d="M${x - 4 + i * 9} ${y - 36} q4.5 5 9 0" fill="${i % 2 ? c2 : c1}" stroke="${C.outline}" stroke-width=".6"/>`
    }
    t += `<circle cx="${x + 10}" cy="${y - 16}" r="3.5" fill="#d9453a"/><circle cx="${x + 17}" cy="${y - 16}" r="3.5" fill="#e8a23a"/><circle cx="${x + 24}" cy="${y - 16}" r="3.5" fill="#86b04a"/>`
    t += `<rect x="${x + 30}" y="${y - 20}" width="10" height="5" fill="#e6d3a6" stroke="${C.outline}" stroke-width=".5"/>`
    return t
  }
  if (s >= 5) {
    // a timbered market hall at the back
    const w = s === 5 ? 96 : 120
    o += box({ x: 70, y: GY - 34, w, d: 34, h: 30, front: C.plaster, side: C.plasterSide })
    o += `<g stroke="${C.timber}" stroke-width="2.4">${[0, 1, 2, 3, 4].map(i => `<line x1="${70 + i * w / 4}" y1="${GY - 34}" x2="${70 + i * w / 4}" y2="${GY - 64}"/>`).join('')}</g>`
    o += gableRoof({ x: 70, y: GY - 34, w, d: 34, h: 30, rh: 20, ...(s === 5 ? ROOFS.red : ROOFS.slate), gable: C.plasterSide, lines: 4 })
    o += win(84, GY - 54, 7, 8, true) + win(104, GY - 54) + win(130, GY - 54, 7, 8, s >= 6) + win(150, GY - 54)
    if (s >= 6) o += flag(70 + w / 2 + 10, GY - 92, GOLD, 18)
  }
  if (s === 1) return o + stall(84, GY - 4, '#b8382a', '#f1e6cc') + barrel(60, GY + 2) + sack(150, GY + 4) + crate(160, GY + 2, 11)
  o += stall(30, GY - 22, '#b8382a', '#f1e6cc')
  if (s >= 3) o += stall(122, GY - 30 + (s >= 5 ? 18 : 0), '#3a5f99', '#f1e6cc')
  o += stall(76, GY + 2, '#d59a22', '#f1e6cc')
  o += barrel(26, GY + 2) + barrel(38, GY + 4) + crate(186, GY + 2, 11) + crate(198, GY - 6, 9) + sack(176, GY + 4)
  if (s >= 4) o += cart(170, GY + 16, '#e8a23a') + well(212, GY - 14) + person(140, GY + 14, '#3a5f99') + person(60, GY + 16, '#7a3b22')
  return o
}

ART.manor = () => shadow(GX + 14, GY - 10, 104, 24) +
  tower({ cx: 46, y: GY + 2, r: 14, h: 64, roof: C.slate, roofDark: C.slateDark, rh: 30, id: 'mt1' }) +
  box({ x: 56, y: GY, w: 116, d: 50, h: 58, front: C.plaster, side: C.plasterSide }) +
  `<g stroke="${C.timber}" stroke-width="2.6">` +
  [56, 85, 114, 143, 172].map(x => `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 58}"/>`).join('') +
  `<line x1="56" y1="${GY - 29}" x2="172" y2="${GY - 29}"/></g>` +
  gableRoof({ x: 56, y: GY, w: 116, d: 50, h: 58, rh: 30, roof: C.slate, dark: C.slateDark, light: C.slateLight, gable: C.plasterSide, lines: 5 }) +
  box({ x: 104, y: GY - 66, w: 20, d: 8, h: 12, front: C.plaster, side: C.plasterSide }) +
  poly([[101, GY - 77], [127, GY - 77], [114, GY - 90]], C.slate, `stroke="${C.outline}"`) + win(110, GY - 76, 8, 8, true) +
  door(105, GY, 18, 22, '#5a2e14') + win(64, GY - 20) + win(92, GY - 20, 7, 8, true) + win(130, GY - 20) + win(156, GY - 20) +
  win(64, GY - 48) + win(92, GY - 48) + win(130, GY - 48, 7, 8, true) + win(156, GY - 48) +
  tower({ cx: 194, y: GY - 10, r: 13, h: 70, roof: C.slate, roofDark: C.slateDark, rh: 30, id: 'mt2' }) +
  flag(194, GY - 108, GOLD, 20) + `<rect x="100" y="${GY + 2}" width="28" height="4" fill="#c9c0ae" stroke="${C.outline}" stroke-width=".6"/>`

ART.rampart = (s) => {
  let o = shadow(GX + 10, GY - 6, 90, 18)
  if (s <= 2) {
    // wooden gate in the palisade; a gatehouse with wooden towers from stage 2
    const stake = (x, y, h) => `<path d="M${x} ${y} v-${h} l3 -6 l3 6 v${h}z" fill="${C.wood}" stroke="${C.outline}" stroke-width=".8"/>`
    for (let x = 6; x < 84; x += 7) o += stake(x, GY - 4 + (x - 6) * 0.05, 30)
    for (let x = 156; x < 234; x += 7) o += stake(x, GY - 4, 30)
    if (s === 2) {
      o += squareTower({ x: 66, y: GY + 4, w: 26, d: 20, h: 62, front: C.wood, side: C.woodSide, roof: ROOFS.shingle, rh: 18, stone: false }) + planks(66, 92, GY + 4, 62, 6)
      o += squareTower({ x: 148, y: GY + 4, w: 26, d: 20, h: 62, front: C.wood, side: C.woodSide, roof: ROOFS.shingle, rh: 18, stone: false }) + planks(148, 174, GY + 4, 62, 6)
    }
    o += `<rect x="92" y="${GY - 44}" width="56" height="6" fill="${C.timberDark}" stroke="${C.outline}"/>`
    o += `<rect x="96" y="${GY - 38}" width="5" height="38" fill="${C.wood}" stroke="${C.outline}"/><rect x="139" y="${GY - 38}" width="5" height="38" fill="${C.wood}" stroke="${C.outline}"/>`
    o += `<rect x="101" y="${GY - 32}" width="38" height="32" fill="#6b4426" stroke="${C.outline}"/>` + planks(101, 139, GY, 32, 6, '#4a2d17')
    o += `<path d="M101 ${GY - 26} l38 20" stroke="#4a2d17" stroke-width="2.4"/>`
    return o + flag(120, GY - 44, '#a3231a', 18)
  }
  o += box({ x: 4, y: GY - 4, w: 66, d: 18, h: 30, front: C.stone, side: C.stoneSide, top: C.stoneTop })
  o += box({ x: 166, y: GY - 4, w: 66, d: 18, h: 30, front: C.stone, side: C.stoneSide, top: C.stoneTop })
  const th = s === 3 ? 58 : s === 4 ? 68 : 78
  if (s === 3) {
    o += squareTower({ x: 62, y: GY + 4, w: 30, d: 22, h: th }) + squareTower({ x: 148, y: GY + 4, w: 30, d: 22, h: th })
  } else {
    o += tower({ cx: 78, y: GY + 4, r: 17, h: th, crenel: s === 4, roof: C.slate, roofDark: C.slateDark, rh: 28, id: `r${s}a` })
    o += tower({ cx: 162, y: GY + 4, r: 17, h: th, crenel: s === 4, roof: C.slate, roofDark: C.slateDark, rh: 28, id: `r${s}b` })
  }
  o += box({ x: 92, y: GY, w: 56, d: 26, h: 52, front: C.stone, side: C.stoneSide, top: C.stoneTop })
  o += crenels(94, GY - 52, 56, 4)
  o += `<path d="M106 ${GY} V${GY - 26} a14 14 0 0 1 28 0 V${GY}z" fill="#2a1d12" stroke="${C.outline}"/>`
  for (let x = 109; x < 134; x += 5) o += `<line x1="${x}" y1="${GY - 34}" x2="${x}" y2="${GY - 12}" stroke="${s >= 5 ? '#8a7a52' : '#6b6156'}" stroke-width="1.6"/>`
  o += `<line x1="106" y1="${GY - 20}" x2="134" y2="${GY - 20}" stroke="#6b6156" stroke-width="1.4"/>`
  const fy = s === 3 ? GY - th : s === 4 ? GY - th - 2 : GY - th - 24
  o += flag(78, fy, '#a3231a', 18) + flag(162, fy, '#a3231a', 18)
  if (s >= 5) o += banner(99, GY - 48, '#a3231a', 18) + banner(129, GY - 48, '#a3231a', 18) + lantern(102, GY - 4) + lantern(138, GY - 4)
  return o
}

ART.sawmill = (s) => {
  let o = shadow(GX + 10, GY - 6, 70 + s * 6, 20)
  o += tree(196, GY - 26, 0.9, 'pine') + tree(212, GY - 6, 0.8, 'pine')
  if (s === 1) {
    o += `<rect x="70" y="${GY - 34}" width="4" height="34" fill="${C.wood}" stroke="${C.outline}"/><rect x="130" y="${GY - 34}" width="4" height="34" fill="${C.wood}" stroke="${C.outline}"/>`
    o += poly([[64, GY - 32], [140, GY - 32], [140 + 16, GY - 44], [64 + 16, GY - 44]], C.thatch, `stroke="${C.outline}"`)
    o += logPile(110, GY + 2, 5)
    o += `<g stroke="${C.timberDark}" stroke-width="2.4"><line x1="150" y1="${GY + 2}" x2="160" y2="${GY - 14}"/><line x1="170" y1="${GY + 2}" x2="160" y2="${GY - 14}"/></g>`
    return o + `<rect x="140" y="${GY - 20}" width="40" height="8" rx="3" fill="#8d5f33" stroke="${C.outline}"/>`
  }
  if (s >= 6) o += waterWheel(42, GY - 26, 20)
  const w = s === 2 ? 70 : 88
  const x = 64
  o += box({ x, y: GY - 6, w, d: 42, h: 34 + (s >= 5 ? 8 : 0), front: s >= 5 ? C.plaster : C.wood, side: s >= 5 ? C.plasterSide : C.woodSide })
  const h = 34 + (s >= 5 ? 8 : 0)
  if (s >= 5) o += box({ x: x - 1, y: GY - 5, w: w + 2, d: 0, h: 10, front: C.stone, side: C.stoneSide }) + joints(x - 1, x + w + 1, GY - 10, GY - 14, 5) +
    `<g stroke="${C.timber}" stroke-width="2.4">${[0, 1, 2, 3].map(i => `<line x1="${x + i * w / 3}" y1="${GY - 15}" x2="${x + i * w / 3}" y2="${GY - 6 - h}"/>`).join('')}</g>`
  else { for (let yy = GY - 12; yy > GY - 40; yy -= 6) o += `<line x1="${x}" y1="${yy}" x2="${x + w}" y2="${yy}" stroke="${C.woodSide}" stroke-width=".9"/>` }
  o += gableRoof({ x, y: GY - 6, w, d: 42, h, rh: 22, ...roofOf(s), gable: s >= 5 ? C.plasterSide : C.woodSide })
  o += door(x + w / 2 - 8, GY - 6, 16, 22) + win(76, GY - 28, 7, 8, s >= 5) + win(x + w - 20, GY - 28)
  o += logPile(60, GY + 6)
  if (s >= 4) o += logPile(36, GY - 14, 5)
  o += `<g stroke="${C.timberDark}" stroke-width="2.4"><line x1="160" y1="${GY + 2}" x2="170" y2="${GY - 14}"/><line x1="180" y1="${GY + 2}" x2="170" y2="${GY - 14}"/></g>`
  o += `<rect x="150" y="${GY - 20}" width="40" height="8" rx="3" fill="#8d5f33" stroke="${C.outline}"/>`
  o += `<path d="M168 ${GY - 34} l14 16 l3 -2 l-14 -16z" fill="#cfd4d8" stroke="${C.outline}" stroke-width=".8"/>`
  if (s >= 3) o += cart(150, GY + 18)
  if (s >= 4) o += person(196, GY + 14, '#5b3a1e')
  return o
}

ART.quarry = (s) => {
  let o = shadow(GX, GY - 10, 100, 26, 0.18)
  const k = 0.6 + s * 0.08 // the pit gets bigger
  o += `<ellipse cx="110" cy="${GY - 16}" rx="${f(88 * k)}" ry="${f(30 * k)}" fill="#a8653a" stroke="${C.outline}" stroke-width="1.2"/>`
  o += `<ellipse cx="112" cy="${GY - 12}" rx="${f(68 * k)}" ry="${f(22 * k)}" fill="#8e4f2b"/>`
  if (s >= 2) o += `<ellipse cx="114" cy="${GY - 8}" rx="${f(46 * k)}" ry="${f(14 * k)}" fill="#77401f"/>`
  if (s >= 3) o += `<ellipse cx="116" cy="${GY - 5}" rx="${f(24 * k)}" ry="${f(7 * k)}" fill="#5f3016"/>`
  if (s >= 5) o += `<ellipse cx="117" cy="${GY - 3}" rx="${f(10 * k)}" ry="${f(3 * k)}" fill="#4f86b5" opacity=".8"/>`
  o += `<line x1="96" y1="${GY - 30}" x2="104" y2="${GY - 54}" stroke="${C.timberDark}" stroke-width="2"/><path d="M92 ${GY - 32} l8 2 l-3 8 l-7 -3z" fill="#9aa0a6" stroke="${C.outline}" stroke-width=".6"/>`
  if (s >= 2) o += `<path d="M40 ${GY - 4} h22 l-4 9 h-16z" fill="${C.wood}" stroke="${C.outline}"/><circle cx="66" cy="${GY + 6}" r="4" fill="none" stroke="${C.outline}" stroke-width="1.6"/>` +
    `<path d="M44 ${GY - 6} q8 -6 16 0" fill="#b5653a"/><line x1="40" y1="${GY - 2}" x2="30" y2="${GY + 4}" stroke="${C.timberDark}" stroke-width="2"/>`
  if (s >= 3) {
    // drying shed with bricks
    o += box({ x: 150, y: GY - 34, w: 50, d: 26, h: 4, front: '#b0703e', side: '#8a5530', top: '#c4834e' })
    o += `<rect x="152" y="${GY - 62}" width="3" height="28" fill="${C.timberDark}"/><rect x="196" y="${GY - 62}" width="3" height="28" fill="${C.timberDark}"/>`
    o += poly([[146, GY - 58], [204, GY - 58], [204 + 16, GY - 70], [146 + 16, GY - 70]], s >= 5 ? C.roofRed : C.thatch, `stroke="${C.outline}"`)
    for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) o += `<rect x="${156 + c * 10 + r * 2}" y="${GY - 40 - r * 5}" width="9" height="5" fill="#c4683a" stroke="#6a3216" stroke-width=".6"/>`
  }
  if (s >= 4) {
    // a brick kiln with smoke
    o += `<path d="M16 ${GY - 30} q0 -34 22 -34 q22 0 22 34z" fill="#9a4a2a" stroke="${C.outline}"/>`
    o += `<path d="M30 ${GY - 30} v-10 a8 8 0 0 1 16 0 v10z" fill="${C.glow}" stroke="${C.outline}"/>` + smoke(38, GY - 66)
  }
  if (s >= 6) {
    // a crane lifting clay out of the pit
    o += `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="70" y1="${GY - 36}" x2="70" y2="${GY - 96}"/><line x1="64" y1="${GY - 92}" x2="126" y2="${GY - 70}"/></g>`
    o += `<line x1="122" y1="${GY - 71}" x2="122" y2="${GY - 40}" stroke="${C.outline}"><animate attributeName="y2" values="${GY - 40};${GY - 58};${GY - 40}" dur="3.4s" repeatCount="indefinite"/></line>`
    o += `<rect x="116" y="${GY - 40}" width="12" height="9" fill="#a8653a" stroke="${C.outline}"><animate attributeName="y" values="${GY - 40};${GY - 58};${GY - 40}" dur="3.4s" repeatCount="indefinite"/></rect>`
  }
  if (s >= 5) o += person(140, GY + 6, '#7a3b22') + person(84, GY - 2, '#5b3a1e')
  return o
}

ART.mine = (s) => {
  let o = shadow(GX + 10, GY - 10, 104, 24)
  o += poly([[14, GY], [40, GY - 58], [78, GY - 96], [120, GY - 110], [160, GY - 88], [198, GY - 52], [226, GY]], '#8f897d', `stroke="#4c463d" stroke-width="1.2"`)
  o += poly([[120, GY - 110], [160, GY - 88], [198, GY - 52], [226, GY], [150, GY]], '#746e63')
  o += poly([[40, GY - 58], [78, GY - 96], [120, GY - 110], [92, GY - 70]], '#aaa497')
  o += `<path d="M60 ${GY - 40} l12 -6 M150 ${GY - 70} l10 4 M176 ${GY - 30} l12 -4" stroke="#4c463d" stroke-width="1.2"/>`
  o += `<path d="M30 ${GY - 30} q10 -8 20 -2 M170 ${GY - 94} q6 -6 14 -2" stroke="#5f8d3c" stroke-width="5" stroke-linecap="round" fill="none"/>`
  // the entrance: timber, then stone from stage 5
  o += `<path d="M92 ${GY} V${GY - 36} a24 22 0 0 1 48 0 V${GY}z" fill="#1d150e" stroke="${C.outline}"/>`
  if (s >= 5) {
    o += `<path d="M84 ${GY} V${GY - 38} a32 28 0 0 1 64 0 V${GY} h-8 V${GY - 36} a24 22 0 0 0 -48 0 V${GY}z" fill="${C.stone}" stroke="${C.outline}"/>`
    o += `<rect x="111" y="${GY - 64}" width="10" height="8" fill="${C.stoneTop}" stroke="${C.outline}"/>` + lantern(84, GY - 40) + lantern(148, GY - 40)
  } else {
    o += `<rect x="88" y="${GY - 46}" width="6" height="46" fill="${C.wood}" stroke="${C.outline}"/><rect x="138" y="${GY - 46}" width="6" height="46" fill="${C.wood}" stroke="${C.outline}"/>`
    o += `<rect x="84" y="${GY - 52}" width="64" height="8" fill="${C.wood}" stroke="${C.outline}"/>`
  }
  if (s >= 2) {
    o += `<g stroke="#4a3220" stroke-width="2"><line x1="104" y1="${GY}" x2="88" y2="${GY + 14}"/><line x1="128" y1="${GY}" x2="134" y2="${GY + 14}"/></g>`
    o += `<g stroke="#6b5a48" stroke-width="2">${[0, 5, 10].map(i => `<line x1="${98 - i * 0.6}" y1="${GY + 3 + i}" x2="${130 + i * 0.3}" y2="${GY + 3 + i}"/>`).join('')}</g>`
    o += `<path d="M96 ${GY - 6} h36 l-4 14 h-28z" fill="#5d5f63" stroke="${C.outline}"/>`
    o += `<circle cx="104" cy="${GY - 8}" r="5" fill="#7d8188"/><circle cx="114" cy="${GY - 10}" r="6" fill="#6a6e75"/><circle cx="124" cy="${GY - 8}" r="5" fill="#8b9097"/>`
    o += `<circle cx="104" cy="${GY + 9}" r="3" fill="#2a2a2a"/><circle cx="126" cy="${GY + 9}" r="3" fill="#2a2a2a"/>`
  }
  if (s >= 3) o += `<path d="M160 ${GY + 4} q14 -22 30 0z" fill="#6a6e75" stroke="${C.outline}"/><circle cx="170" cy="${GY - 4}" r="2" fill="#a9b6c2"/><circle cx="178" cy="${GY - 2}" r="2" fill="#a9b6c2"/>`
  o += `<line x1="56" y1="${GY + 2}" x2="64" y2="${GY - 20}" stroke="${C.timberDark}" stroke-width="2"/><path d="M58 ${GY - 22} q8 -6 14 2 q-8 -2 -14 -2z" fill="#9aa0a6" stroke="${C.outline}" stroke-width=".6"/>`
  if (s >= 4) {
    // a winch headframe on the hill
    o += `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="152" y1="${GY - 84}" x2="164" y2="${GY - 128}"/><line x1="178" y1="${GY - 70}" x2="164" y2="${GY - 128}"/><line x1="156" y1="${GY - 104}" x2="174" y2="${GY - 96}"/></g>`
    o += `<circle cx="164" cy="${GY - 126}" r="6" fill="none" stroke="${C.timberDark}" stroke-width="2.4"/><line x1="164" y1="${GY - 120}" x2="164" y2="${GY - 92}" stroke="${C.outline}"/>`
  }
  if (s >= 5) {
    // a miners' hut
    o += box({ x: 186, y: GY + 4, w: 34, d: 20, h: 22, front: C.wood, side: C.woodSide }) + planks(186, 220, GY + 4, 22, 6)
    o += gableRoof({ x: 186, y: GY + 4, w: 34, d: 20, h: 22, rh: 14, ...roofOf(s), gable: C.woodSide, lines: 2 }) + win(198, GY - 10, 7, 8, true)
  }
  if (s >= 6) o += person(74, GY + 10, '#4a4d52') + person(150, GY + 14, '#4a4d52') + `<path d="M40 ${GY + 8} q14 -16 28 0z" fill="#6a6e75" stroke="${C.outline}"/><circle cx="52" cy="${GY + 2}" r="2" fill="${GOLD}"/>`
  return o
}

ART.storehouse = (s) => {
  let o = shadow(GX + 14, GY - 8, 70 + s * 6, 22)
  if (s === 1) {
    o += box({ x: 70, y: GY, w: 70, d: 40, h: 30, front: C.wood, side: C.woodSide }) + planks(70, 140, GY, 30)
    o += gableRoof({ x: 70, y: GY, w: 70, d: 40, h: 30, rh: 20, ...ROOFS.thatch, gable: C.woodSide })
    o += `<rect x="94" y="${GY - 22}" width="22" height="22" fill="#4a2d17" stroke="${C.outline}"/>`
    return o + crate(36, GY + 2, 12) + crate(50, GY + 4, 10) + sack(160, GY + 2)
  }
  const w = s === 2 ? 96 : 120
  const stone = s >= 5
  const h = 46 + (s >= 6 ? 10 : 0)
  if (s >= 4) {
    // a side annex
    o += box({ x: 166, y: GY - 10, w: 40, d: 34, h: 30, front: stone ? C.stone : C.wood, side: stone ? C.stoneSide : C.woodSide })
    o += gableRoof({ x: 166, y: GY - 10, w: 40, d: 34, h: 30, rh: 16, ...roofOf(s), gable: stone ? C.stoneSide : C.woodSide, lines: 2 })
    o += `<rect x="178" y="${GY - 28}" width="14" height="18" fill="#4a2d17" stroke="${C.outline}"/>`
  }
  o += box({ x: 46, y: GY, w, d: 56, h, front: stone ? C.stone : C.wood, side: stone ? C.stoneSide : C.woodSide })
  if (stone) o += joints(46, 46 + w, GY - 10, GY - h + 4)
  else o += planks(46, 46 + w, GY, h)
  o += `<rect x="46" y="${GY - h - 2}" width="${w}" height="5" fill="${C.timber}" stroke="${C.outline}" stroke-width=".8"/>`
  o += gableRoof({ x: 46, y: GY, w, d: 56, h, rh: 30, ...roofOf(s), gable: stone ? C.stoneSide : C.woodSide, lines: 6 })
  const dx = 46 + w / 2 - 18
  o += `<rect x="${dx}" y="${GY - 32}" width="36" height="32" fill="#4a2d17" stroke="${C.outline}"/>`
  o += `<path d="M${dx} ${GY - 32} l18 32 M${dx + 18} ${GY - 32} l-18 32 M${dx + 18} ${GY - 32} l18 32 M${dx + 36} ${GY - 32} l-18 32" stroke="${C.wood}" stroke-width="2"/>`
  o += `<line x1="${dx + 18}" y1="${GY - 32}" x2="${dx + 18}" y2="${GY}" stroke="${C.outline}"/>`
  if (s >= 3) o += `<rect x="${dx + 12}" y="${GY - h - 16}" width="12" height="10" fill="#3a2614"/><line x1="${dx + 18}" y1="${GY - h - 28}" x2="${dx + 18}" y2="${GY - h - 8}" stroke="${C.timberDark}" stroke-width="3"/>`
  if (s >= 6) o += win(56, GY - 46, 7, 8, true) + win(46 + w - 16, GY - 46, 7, 8, true) + banner(dx + 12, GY - h + 6, '#a3231a', 16)
  o += crate(18, GY + 2, 12) + crate(32, GY + 4, 10) + crate(22, GY - 9, 10)
  if (s >= 3) o += sack(176 + (s >= 4 ? 30 : 0), GY + 8) + barrel(200 + (s >= 4 ? 14 : 0), GY + 6)
  if (s >= 5) o += cart(130, GY + 18, '#d9c79c') + person(118, GY + 14, '#5b3a1e')
  return o
}

ART.granary = (s) => {
  let o = shadow(GX + 10, GY - 6, 70 + s * 6, 20)
  const body = s >= 5 ? C.stone : '#d8c39a'
  const dark = s >= 5 ? C.stoneSide : '#a8916a'
  const roof = s >= 5 ? C.roofRed : C.thatch
  const roofDark = s >= 5 ? C.roofRedDark : C.thatchDark
  if (s >= 6) o += windmill(212, GY - 34)
  if (s >= 4) o += tower({ cx: 36, y: GY - 12, r: 22, h: 40, body, dark, roof, roofDark, rh: 30, id: `g${s}b` })
  const r = s === 1 ? 24 : 34
  o += tower({ cx: 82, y: GY, r, h: s === 1 ? 38 : 52, body, dark, roof, roofDark, rh: s === 1 ? 32 : 44, id: `g${s}a` })
  o += door(74, GY + 6, 16, 22, '#6b4426')
  if (s === 1) return o + sack(130, GY + 4) + sack(140, GY + 6, '#cdb98a')
  const bx = s >= 6 ? 118 : 128
  o += box({ x: bx, y: GY + 2, w: 66, d: 36, h: 28, front: '#a7402a', side: '#7e2f1b' })
  o += `<path d="M${bx + 18} ${GY + 2} V${GY - 18} h30 V${GY + 2}" fill="#5a2012" stroke="${C.outline}"/><path d="M${bx + 18} ${GY - 18} l30 20 m0 -20 l-30 20" stroke="#efe2c4" stroke-width="1.6"/>`
  o += gableRoof({ x: bx, y: GY + 2, w: 66, d: 36, h: 28, rh: 20, ...(s <= 2 ? ROOFS.thatch : roofOf(s)), gable: '#7e2f1b' })
  o += sack(30, GY + 4) + sack(40, GY + 6, '#cdb98a') + sack(34, GY - 6)
  if (s >= 3 && s < 6) o += `<path d="M200 ${GY + 4} q10 -20 22 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`
  if (s >= 3) o += cart(140, GY + 18, C.thatchLight)
  if (s >= 5) o += person(112, GY + 14, '#7a3b22')
  return o
}

for (const [key, stages] of Object.entries(STAGES)) {
  for (let s = 1; s <= stages; s++) {
    seed = 7 + s // trees and other random bits stay the same on every run
    sprite(`${key}-${s}`, ART[key](s))
  }
}
// The plain key (scene.<key>) is the building's middle stage, used where no level is known (e.g. the login banner).
for (const [key, stages] of Object.entries(STAGES)) {
  seed = 7
  sprite(key, ART[key](Math.min(stages, 4)))
}

// An empty plot where a building can stand.
sprite('site',
  `<ellipse cx="${GX}" cy="${GY - 14}" rx="74" ry="24" fill="#a88a5a" opacity=".55"/>` +
  `<ellipse cx="${GX}" cy="${GY - 14}" rx="62" ry="18" fill="#c2a571" opacity=".6"/>` +
  [[54, GY - 14], [120, GY - 36], [186, GY - 14], [120, GY + 8]].map(([x, y]) =>
    `<rect x="${x - 2}" y="${y - 14}" width="4" height="15" fill="${C.wood}" stroke="${C.outline}" stroke-width=".7"/>`).join('') +
  `<path d="M54 ${GY - 26} L120 ${GY - 48} L186 ${GY - 26} L120 ${GY - 4} Z" fill="none" stroke="#e8dcc0" stroke-width="1.2" stroke-dasharray="4 3"/>`)

// Scaffolding shown over a building while it is being upgraded.
sprite('scaffold',
  `<g stroke="#7a5230" stroke-width="3" stroke-linecap="round">` +
  `<line x1="40" y1="${GY + 4}" x2="40" y2="${GY - 74}"/><line x1="200" y1="${GY + 4}" x2="200" y2="${GY - 74}"/>` +
  `<line x1="34" y1="${GY - 30}" x2="206" y2="${GY - 30}"/><line x1="34" y1="${GY - 64}" x2="206" y2="${GY - 64}"/></g>` +
  `<g stroke="#9c6d40" stroke-width="2"><line x1="40" y1="${GY - 30}" x2="80" y2="${GY - 64}"/><line x1="200" y1="${GY - 30}" x2="160" y2="${GY - 64}"/></g>` +
  `<rect x="30" y="${GY - 34}" width="40" height="5" fill="#b8874f" stroke="${C.outline}" stroke-width=".7"/>` +
  `<rect x="170" y="${GY - 68}" width="40" height="5" fill="#b8874f" stroke="${C.outline}" stroke-width=".7"/>` +
  // crane with a load that goes up and down
  `<line x1="206" y1="${GY - 64}" x2="206" y2="${GY - 110}" stroke="#7a5230" stroke-width="3"/>` +
  `<line x1="206" y1="${GY - 108}" x2="170" y2="${GY - 108}" stroke="#7a5230" stroke-width="3"/>` +
  `<line x1="174" y1="${GY - 108}" x2="174" y2="${GY - 80}" stroke="#3b2614" stroke-width="1"><animate attributeName="y2" values="${GY - 80};${GY - 96};${GY - 80}" dur="3s" repeatCount="indefinite"/></line>` +
  `<rect x="168" y="${GY - 80}" width="12" height="8" fill="#b0703e" stroke="${C.outline}" stroke-width=".7"><animate attributeName="y" values="${GY - 80};${GY - 96};${GY - 80}" dur="3s" repeatCount="indefinite"/></rect>`)

// --- Ground and walls (1200 x 780) ------------------------------------------------------------------------

const W = 1200
const H = 780
// The wall: an ellipse around the inner village with the gate at the bottom.
const WALL = { cx: 600, cy: 405, rx: 400, ry: 262 }
const GATE = { x: 600, y: WALL.cy + WALL.ry }
// Where the buildings inside the wall stand (same numbers as SCENE_SPOTS in the client); paths lead to them.
const INNER_SPOTS = { keep: [600, 290], storehouse: [405, 282], smithy: [795, 268], barracks: [345, 432], stables: [850, 412],
  workshop: [405, 582], market: [650, 556], manor: [830, 560], gate: [600, 660] }

function wallPoints(dy = 0, from = 0, to = 360) {
  const list = []
  for (let a = from; a <= to; a += 3) {
    const r = (a * Math.PI) / 180
    list.push([WALL.cx + WALL.rx * Math.cos(r), WALL.cy + dy + WALL.ry * Math.sin(r)])
  }
  return list
}
const pathOf = list => 'M' + list.map(([x, y]) => `${f(x)} ${f(y)}`).join(' L')

function grassTexture() {
  return `<filter id="grain" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".9" numOctaves="2" seed="4"/>` +
    `<feColorMatrix values="0 0 0 0 .2  0 0 0 0 .3  0 0 0 0 .1  0 0 0 .55 0"/><feComposite in2="SourceGraphic" operator="in"/></filter>` +
    `<filter id="patches" x="0" y="0" width="100%" height="100%"><feTurbulence type="fractalNoise" baseFrequency=".006" numOctaves="3" seed="11"/>` +
    `<feColorMatrix values="0 0 0 0 .25  0 0 0 0 .42  0 0 0 0 .12  0 0 0 1.4 -.55"/></filter>` +
    `<filter id="soft" x="-20%" y="-20%" width="140%" height="140%"><feGaussianBlur stdDeviation="8"/></filter>` +
    `<linearGradient id="grass" x1="0" y1="0" x2=".3" y2="1"><stop offset="0" stop-color="#9cbd66"/><stop offset="1" stop-color="#7fa451"/></linearGradient>` +
    `<radialGradient id="vignette" cx=".5" cy=".5" r=".75"><stop offset=".6" stop-color="#000" stop-opacity="0"/><stop offset="1" stop-color="#1d2a0f" stop-opacity=".45"/></radialGradient>` +
    `<pattern id="wheat" width="10" height="10" patternUnits="userSpaceOnUse" patternTransform="rotate(-24)"><rect width="10" height="10" fill="#dcbf5f"/><line x1="0" y1="2" x2="10" y2="2" stroke="#c4a243" stroke-width="2"/></pattern>` +
    `<pattern id="crops" width="10" height="10" patternUnits="userSpaceOnUse" patternTransform="rotate(-24)"><rect width="10" height="10" fill="#7d9f43"/><line x1="0" y1="2" x2="10" y2="2" stroke="#5f8132" stroke-width="2.4"/></pattern>` +
    `<pattern id="soil" width="10" height="10" patternUnits="userSpaceOnUse" patternTransform="rotate(-24)"><rect width="10" height="10" fill="#9c7348"/><line x1="0" y1="2" x2="10" y2="2" stroke="#7d5a35" stroke-width="2.4"/></pattern>`
}

function ground() {
  seed = 17
  let g = `<rect width="${W}" height="${H}" fill="url(#grass)"/>`
  g += `<rect width="${W}" height="${H}" filter="url(#patches)" opacity=".6"/>`
  // fields in the top right corner, by the granary
  const fields = [
    [[880, 40], [1010, 16], [1080, 90], [950, 118], 'wheat'],
    [[1010, 16], [1200, -10], [1200, 70], [1080, 90], 'crops'],
    [[950, 118], [1080, 90], [1140, 150], [1010, 180], 'soil'],
    [[1080, 90], [1200, 70], [1200, 130], [1140, 150], 'wheat'],
  ]
  for (const [a, b, c, d, p] of fields) g += poly([a, b, c, d], `url(#${p})`, `stroke="#6d5a2f" stroke-width="1.5" opacity=".95"`)
  // stream in the bottom left corner with a little bridge
  g += `<path d="M-10 640 C 90 650 140 700 210 790" stroke="#5c8ea8" stroke-width="30" fill="none" stroke-linecap="round" opacity=".95"/>`
  g += `<path d="M-10 640 C 90 650 140 700 210 790" stroke="#89b8cf" stroke-width="14" fill="none" stroke-linecap="round" stroke-dasharray="40 30" opacity=".7">` +
    `<animate attributeName="stroke-dashoffset" from="0" to="-70" dur="4s" repeatCount="indefinite"/></path>`
  g += `<path d="M-10 640 C 90 650 140 700 210 790" stroke="#3d6b45" stroke-width="36" fill="none" opacity=".25" filter="url(#soft)"/>`
  // roads: from the gate down and around the wall to the buildings outside
  const road = (d, wdt = 30) =>
    `<path d="${d}" stroke="#8f7650" stroke-width="${wdt + 6}" fill="none" stroke-linecap="round" stroke-linejoin="round" opacity=".55"/>` +
    `<path d="${d}" stroke="#cdb184" stroke-width="${wdt}" fill="none" stroke-linecap="round" stroke-linejoin="round"/>` +
    `<path d="${d}" stroke="#ddc396" stroke-width="${wdt * 0.35}" fill="none" stroke-linecap="round" stroke-dasharray="2 14" opacity=".8"/>`
  g += road(`M${GATE.x} ${GATE.y - 10} L${GATE.x} ${H + 20}`, 40)
  g += road(`M${GATE.x} ${GATE.y + 46} C 430 720 260 700 190 640 C 130 590 110 470 120 360`, 24)
  g += road(`M${GATE.x} ${GATE.y + 46} C 780 720 930 720 1040 660 C 1110 620 1120 450 1110 300 C 1100 240 1090 220 1070 210`, 24)
  // trodden ground inside the wall and the square
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 6}" rx="${WALL.rx - 18}" ry="${WALL.ry - 14}" fill="#a9b86a" opacity=".55"/>`
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 30}" rx="170" ry="104" fill="#8f7650" opacity=".5"/>`
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 28}" rx="164" ry="100" fill="#d3b98a"/>`
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 28}" rx="120" ry="70" fill="#dcc499" opacity=".8"/>`
  // paved rings on the square
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 28}" rx="70" ry="40" fill="none" stroke="#c2a777" stroke-width="3" stroke-dasharray="10 5"/>`
  // paths from the square to the buildings inside
  for (const [x, y] of Object.values(INNER_SPOTS)) {
    g += `<path d="M${WALL.cx} ${WALL.cy + 28} L${x} ${y}" stroke="#cdb184" stroke-width="18" stroke-linecap="round" opacity=".9"/>`
  }
  g += `<ellipse cx="${WALL.cx}" cy="${WALL.cy + 28}" rx="150" ry="90" fill="#d3b98a" opacity=".6"/>`
  // well in the middle of the square
  g += shadow(612, 440, 30, 9, 0.3)
  g += `<ellipse cx="600" cy="436" rx="22" ry="9" fill="#2f4d5c" stroke="${C.outline}" stroke-width="1.2"/>`
  g += `<path d="M578 436 v12 a22 9 0 0 0 44 0 v-12 a22 9 0 0 1 -44 0z" fill="${C.stone}" stroke="${C.outline}" stroke-width="1.2"/>`
  g += `<path d="M578 442 a22 9 0 0 0 44 0" fill="none" stroke="${C.stoneDark}" stroke-width=".8"/>`
  g += `<g stroke="${C.timberDark}" stroke-width="3"><line x1="582" y1="440" x2="582" y2="404"/><line x1="618" y1="440" x2="618" y2="404"/></g>`
  g += poly([[574, 408], [626, 408], [618, 392], [582, 392]], C.roofRed, `stroke="${C.outline}" stroke-width="1"`)
  g += `<line x1="600" y1="408" x2="600" y2="428" stroke="#3b2614" stroke-width="1"/><rect x="595" y="426" width="10" height="7" fill="${C.wood}" stroke="${C.outline}" stroke-width=".6"/>`
  // little life on the square: a cart and some crates
  g += crate(520, 486, 10) + barrel(536, 488, 0.9) + sack(690, 480)
  // grass tufts and flowers inside the wall
  for (let i = 0; i < 90; i++) {
    const a = rnd() * Math.PI * 2
    const r = 0.35 + rnd() * 0.58
    const x = WALL.cx + Math.cos(a) * (WALL.rx - 30) * r
    const y = WALL.cy + 10 + Math.sin(a) * (WALL.ry - 30) * r
    const px = (x - WALL.cx) / 175
    const py = (y - WALL.cy - 28) / 108
    if (px * px + py * py < 1) continue
    if (rnd() < 0.7) g += `<path d="M${f(x)} ${f(y)} l-3 -6 M${f(x)} ${f(y)} l0 -8 M${f(x)} ${f(y)} l3 -6" stroke="#5f8d3c" stroke-width="1.4" stroke-linecap="round"/>`
    else g += `<circle cx="${f(x)}" cy="${f(y)}" r="2" fill="${pick(['#f3e6a1', '#e9a0b8', '#ffffff', '#c8a0e0'])}"/>`
  }
  for (const [x, y, s] of [[270, 520, 0.9], [300, 330, 0.85], [940, 340, 0.8], [520, 220, 0.75], [700, 200, 0.7], [520, 640, 0.75]]) g += tree(x, y, s)
  g += `<path d="M960 500 q14 -30 30 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/><path d="M244 360 q12 -24 26 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`
  // rocks and bushes
  for (const [x, y, s] of [[60, 120, 1.3], [104, 150, 0.9], [1150, 470, 1.2], [1170, 500, 0.8], [300, 740, 1], [960, 760, 0.9], [36, 520, 0.9]]) g += rock(x, y, s)
  for (let i = 0; i < 26; i++) {
    const x = rnd() * W
    const y = rnd() * H
    const dx = (x - WALL.cx) / (WALL.rx + 30)
    const dy = (y - WALL.cy) / (WALL.ry + 30)
    if (dx * dx + dy * dy < 1.1) continue
    g += `<circle cx="${f(x)}" cy="${f(y)}" r="${f(4 + rnd() * 5)}" fill="#5f8d3c" opacity=".75"/>`
    g += `<circle cx="${f(x + 4)}" cy="${f(y - 2)}" r="${f(3 + rnd() * 3)}" fill="#7aa64c" opacity=".8"/>`
  }
  // forest along the edges, drawn back to front
  const trees = []
  for (let x = -10; x < 860; x += 26 + rnd() * 14) trees.push([x, 30 + rnd() * 34, 0.9 + rnd() * 0.5])
  for (let x = 10; x < 820; x += 40 + rnd() * 30) trees.push([x, 76 + rnd() * 30, 0.9 + rnd() * 0.3])
  for (let y = 120; y < 560; y += 34 + rnd() * 20) {
    const x = 18 + rnd() * 30
    if (y > 270 && y < 400) continue // room for the sawmill
    trees.push([x, y, 1 + rnd() * 0.4])
  }
  for (let y = 250; y < 470; y += 30 + rnd() * 16) trees.push([1170 + rnd() * 20, y, 1 + rnd() * 0.3])
  for (let x = 720; x < 1200; x += 40 + rnd() * 30) if (x < 960 || x > 1150) trees.push([x, 772 + rnd() * 12, 1 + rnd() * 0.4])
  for (let x = 240; x < 520; x += 36 + rnd() * 24) trees.push([x, 774 + rnd() * 10, 1 + rnd() * 0.3])
  trees.sort((a, b) => a[1] - b[1])
  for (const [x, y, s] of trees) g += tree(x, y, s, rnd() < 0.35 ? 'pine' : 'leaf')
  g += `<rect width="${W}" height="${H}" filter="url(#grain)" opacity=".35"/>`
  g += `<rect width="${W}" height="${H}" fill="url(#vignette)"/>`
  return svg(W, H, g, grassTexture())
}

/** The wall around the village; `kind` is 'palisade' (low levels) or 'stone'. The gate itself is the rampart picture. */
function walls(kind) {
  const gap = 9 // degrees left open on each side of the gate (90 degrees = bottom)
  const segs = [wallPoints(0, 90 + gap, 360 + 90 - gap)]
  let g = ''
  if (kind === 'stone') {
    const face = pathOf(segs[0].map(([x, y]) => [x, y + 10]))
    g += `<path d="${pathOf(segs[0].map(([x, y]) => [x + 8, y + 20]))}" stroke="#1d2a0f" stroke-width="26" fill="none" opacity=".25" filter="url(#blur)"/>`
    g += `<path d="${face}" stroke="${C.stoneSide}" stroke-width="22" fill="none" stroke-linejoin="round"/>`
    g += `<path d="${face}" stroke="${C.stoneDark}" stroke-width="22" fill="none" stroke-dasharray="1 13" opacity=".5"/>`
    g += `<path d="${pathOf(segs[0])}" stroke="${C.outline}" stroke-width="16" fill="none"/>`
    g += `<path d="${pathOf(segs[0])}" stroke="${C.stoneTop}" stroke-width="13" fill="none"/>`
    g += `<path d="${pathOf(segs[0].map(([x, y]) => [x, y - 5]))}" stroke="${C.stone}" stroke-width="6" fill="none" stroke-dasharray="7 6"/>`
    // towers around the wall
    const towers = []
    // (angles chosen so no tower stands behind a building)
    for (const a of [160, 205, 250, 295, 340, 385]) {
      const r = (a * Math.PI) / 180
      towers.push([WALL.cx + WALL.rx * Math.cos(r), WALL.cy + WALL.ry * Math.sin(r), a])
    }
    towers.sort((p, q) => p[1] - q[1])
    towers.forEach(([x, y], i) => { g += `<g>${tower({ cx: f(x), y: f(y + 14), r: 16, h: 50, crenel: i % 2 === 0, id: `wt${i}` })}</g>` })
  } else {
    const line = segs[0]
    g += `<path d="${pathOf(line.map(([x, y]) => [x + 6, y + 14]))}" stroke="#1d2a0f" stroke-width="16" fill="none" opacity=".22" filter="url(#blur)"/>`
    g += `<path d="${pathOf(line.map(([x, y]) => [x, y + 4]))}" stroke="${C.woodSide}" stroke-width="14" fill="none"/>`
    // pointed stakes
    let stakes = ''
    for (let i = 0; i < line.length; i += 1) {
      const [x, y] = line[i]
      stakes += `<path d="M${f(x - 3)} ${f(y + 10)} V${f(y - 8)} l3 -6 l3 6 V${f(y + 10)}z" fill="${i % 2 ? C.wood : C.woodTop}" stroke="${C.outline}" stroke-width=".6"/>`
    }
    g += stakes
    const towers = []
    for (const a of [157, 180, 270, 360, 383]) {
      const r = (a * Math.PI) / 180
      towers.push([WALL.cx + WALL.rx * Math.cos(r), WALL.cy + WALL.ry * Math.sin(r)])
    }
    towers.sort((p, q) => p[1] - q[1])
    for (const [x, y] of towers) {
      g += `<g stroke="${C.outline}" stroke-width="1">` +
        `<line x1="${f(x - 10)}" y1="${f(y + 10)}" x2="${f(x - 8)}" y2="${f(y - 34)}" stroke="${C.timberDark}" stroke-width="3"/>` +
        `<line x1="${f(x + 10)}" y1="${f(y + 10)}" x2="${f(x + 8)}" y2="${f(y - 34)}" stroke="${C.timberDark}" stroke-width="3"/></g>` +
        box({ x: x - 13, y: y - 30, w: 26, d: 14, h: 10, front: C.wood, side: C.woodSide, top: C.woodTop }) +
        poly([[x - 16, y - 40], [x + 16, y - 40], [x + 6, y - 56], [x - 2, y - 56]], C.thatch, `stroke="${C.outline}" stroke-width="1"`)
    }
  }
  return svg(W, H, g)
}

writeFileSync(join(OUT, 'ground.svg'), ground())
writeFileSync(join(OUT, 'wall-palisade.svg'), walls('palisade'))
writeFileSync(join(OUT, 'wall-stone.svg'), walls('stone'))
console.log('scene art written to', OUT)
