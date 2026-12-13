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

sprite('keep',
  shadow(GX + 20, GY - 8, 95, 22) +
  // hall on the left
  box({ x: 28, y: GY, w: 70, d: 40, h: 34, front: C.stone, side: C.stoneSide }) +
  gableRoof({ x: 28, y: GY, w: 70, d: 40, h: 34, rh: 22, roof: C.roofRed, dark: C.roofRedDark, light: C.roofRedLight, gable: C.stoneSide }) +
  win(40, GY - 24) + win(58, GY - 24) + win(76, GY - 24) +
  // main tower
  box({ x: 92, y: GY + 2, w: 56, d: 46, h: 104, front: C.stone, side: C.stoneSide, top: C.stoneTop }) +
  (() => { // crenellations
    let o = ''
    for (let i = 0; i < 5; i++) o += `<rect x="${92 + i * 12}" y="${GY - 110}" width="7" height="8" fill="${C.stone}" stroke="${C.outline}" stroke-width="1"/>`
    for (let i = 0; i < 4; i++) o += poly([[148 + i * 7.1, GY - 102 - i * 4.6], [148 + i * 7.1 + 4.4, GY - 102 - i * 4.6 - 2.8], [148 + i * 7.1 + 4.4, GY - 110 - i * 4.6 - 2.8], [148 + i * 7.1, GY - 110 - i * 4.6]], C.stoneSide, `stroke="${C.outline}" stroke-width="1"`)
    return o
  })() +
  (() => { // stone joints
    let o = ''
    for (let yy = GY - 12; yy > GY - 100; yy -= 12) o += `<line x1="92" y1="${yy}" x2="148" y2="${yy}" stroke="${C.stoneDark}" stroke-width=".6" opacity=".55"/>`
    return o
  })() +
  door(110, GY + 2, 20, 28) + win(104, GY - 62, 6, 10) + win(130, GY - 62, 6, 10) + win(117, GY - 88, 6, 10, true) +
  tower({ cx: 172, y: GY + 6, r: 15, h: 74, rh: 34, id: 'kt1' }) +
  flag(120, GY - 128, '#a3231a', 26) +
  `<path d="M126 ${GY - 125} l4 3 l4 -3 v6 h-8z" fill="#f0c34a" opacity=".9"/>`)

sprite('barracks',
  shadow(GX + 14, GY - 8, 100, 20) +
  fence(18, GY + 2, 18, GY - 30, 3) + fence(18, GY - 30, 50, GY - 42, 3) +
  // training dummy
  `<line x1="38" y1="${GY - 2}" x2="38" y2="${GY - 30}" stroke="${C.timberDark}" stroke-width="3"/>` +
  `<line x1="28" y1="${GY - 22}" x2="48" y2="${GY - 22}" stroke="${C.timberDark}" stroke-width="3"/>` +
  `<circle cx="38" cy="${GY - 34}" r="5" fill="#d9c79c" stroke="${C.outline}"/>` +
  box({ x: 60, y: GY, w: 120, d: 46, h: 36, front: C.plaster, side: C.plasterSide }) +
  // timber frame
  `<g stroke="${C.timber}" stroke-width="3">` +
  [60, 90, 120, 150, 180].map(x => `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 36}"/>`).join('') +
  `<line x1="60" y1="${GY - 18}" x2="180" y2="${GY - 18}"/></g>` +
  `<g stroke="${C.timber}" stroke-width="2"><line x1="90" y1="${GY - 18}" x2="120" y2="${GY - 36}"/><line x1="150" y1="${GY - 18}" x2="120" y2="${GY - 36}"/></g>` +
  gableRoof({ x: 60, y: GY, w: 120, d: 46, h: 36, rh: 26, roof: C.roofRed, dark: C.roofRedDark, light: C.roofRedLight, gable: C.plasterSide, lines: 5 }) +
  door(112, GY, 16, 18) + win(72, GY - 14) + win(98, GY - 14) + win(136, GY - 14) + win(162, GY - 14) +
  // shield and spears over the door
  `<path d="M114 ${GY - 30} h12 v6 q0 7 -6 9 q-6 -2 -6 -9z" fill="#a3231a" stroke="${C.outline}"/>` +
  `<path d="M117 ${GY - 27} l6 6 m0 -6 l-6 6" stroke="#f0c34a" stroke-width="1.5"/>` +
  `<g stroke="#5b3a1e" stroke-width="1.6"><line x1="190" y1="${GY - 2}" x2="196" y2="${GY - 40}"/><line x1="196" y1="${GY - 2}" x2="202" y2="${GY - 40}"/><line x1="202" y1="${GY - 2}" x2="208" y2="${GY - 40}"/></g>` +
  `<g fill="#cfd4d8" stroke="${C.outline}" stroke-width=".6"><path d="M196 ${GY - 40} l-2 -7 l4 0z"/><path d="M202 ${GY - 40} l-2 -7 l4 0z"/><path d="M208 ${GY - 40} l-2 -7 l4 0z"/></g>` +
  `<line x1="186" y1="${GY - 20}" x2="212" y2="${GY - 24}" stroke="${C.timberDark}" stroke-width="2.4"/>`)

sprite('stables',
  shadow(GX + 10, GY - 6, 104, 20) +
  box({ x: 30, y: GY, w: 130, d: 48, h: 32, front: C.wood, side: C.woodSide }) +
  (() => { let o = ''; for (let x = 36; x < 160; x += 8) o += `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 32}" stroke="${C.woodSide}" stroke-width=".8"/>`; return o })() +
  gableRoof({ x: 30, y: GY, w: 130, d: 48, h: 32, rh: 26, roof: C.thatch, dark: C.thatchDark, light: C.thatchLight, gable: C.woodSide, lines: 6 }) +
  [44, 80, 116].map(x => `<rect x="${x}" y="${GY - 22}" width="22" height="22" fill="#3a2614" stroke="${C.outline}"/>` +
    `<path d="M${x} ${GY - 22} l22 22 m0 -22 l-22 22" stroke="${C.wood}" stroke-width="2"/>` +
    `<rect x="${x}" y="${GY - 22}" width="22" height="9" fill="#3a2614" stroke="${C.outline}"/>` +
    `<path d="M${x + 4} ${GY - 15} q7 -9 14 0" fill="#7a4a24"/>`).join('') +
  // paddock with a horse
  fence(160, GY + 4, 222, GY - 18, 4) +
  `<g transform="translate(190 ${GY - 6})"><ellipse cx="0" cy="-12" rx="12" ry="6" fill="#6e4122" stroke="${C.outline}"/>` +
  `<path d="M9 -15 l7 -10 l5 1 l-3 4 l-4 8z" fill="#6e4122" stroke="${C.outline}"/>` +
  `<g stroke="#4a2a14" stroke-width="2.4"><line x1="-8" y1="-8" x2="-9" y2="2"/><line x1="-4" y1="-8" x2="-3" y2="2"/><line x1="5" y1="-8" x2="4" y2="2"/><line x1="9" y1="-8" x2="10" y2="2"/></g>` +
  `<path d="M-12 -13 q-6 2 -6 10" stroke="#3a2010" stroke-width="2.4" fill="none"/></g>` +
  // hay
  `<path d="M14 ${GY} q10 -18 22 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`)

sprite('workshop',
  shadow(GX + 10, GY - 6, 100, 20) +
  // open shed: back wall + posts + roof
  box({ x: 40, y: GY - 2, w: 100, d: 50, h: 40, front: 'none', side: C.woodSide, stroke: 'none' }) +
  poly([[40, GY - 2], [140, GY - 2], [140 + 31, GY - 22], [40 + 31, GY - 22]], '#8c6a42') +
  poly([[40 + 31, GY - 22], [140 + 31, GY - 22], [140 + 31, GY - 62], [40 + 31, GY - 62]], C.woodSide, `stroke="${C.outline}"`) +
  `<rect x="38" y="${GY - 42}" width="5" height="42" fill="${C.wood}" stroke="${C.outline}"/><rect x="137" y="${GY - 42}" width="5" height="42" fill="${C.wood}" stroke="${C.outline}"/>` +
  gableRoof({ x: 40, y: GY, w: 100, d: 50, h: 42, rh: 22, roof: C.shingle, dark: C.shingleDark, light: C.shingleLight, gable: C.woodSide, lines: 4 }) +
  // a siege frame being built
  `<g stroke="${C.timberDark}" stroke-width="3" stroke-linecap="round"><line x1="60" y1="${GY - 8}" x2="118" y2="${GY - 8}"/><line x1="70" y1="${GY - 8}" x2="88" y2="${GY - 34}"/><line x1="108" y1="${GY - 8}" x2="88" y2="${GY - 34}"/><line x1="88" y1="${GY - 34}" x2="64" y2="${GY - 26}"/></g>` +
  `<circle cx="68" cy="${GY - 6}" r="6" fill="none" stroke="${C.timberDark}" stroke-width="2.4"/><circle cx="110" cy="${GY - 6}" r="6" fill="none" stroke="${C.timberDark}" stroke-width="2.4"/>` +
  logPile(196, GY + 4, 6) + `<circle cx="160" cy="${GY - 6}" r="9" fill="none" stroke="#5b3a1e" stroke-width="3"/>` +
  `<line x1="151" y1="${GY - 6}" x2="169" y2="${GY - 6}" stroke="#5b3a1e" stroke-width="1.5"/><line x1="160" y1="${GY - 15}" x2="160" y2="${GY + 3}" stroke="#5b3a1e" stroke-width="1.5"/>`)

sprite('smithy',
  shadow(GX + 12, GY - 6, 86, 18) +
  box({ x: 52, y: GY, w: 92, d: 44, h: 40, front: C.stone, side: C.stoneSide }) +
  (() => { let o = ''; for (let yy = GY - 10; yy > GY - 40; yy -= 10) o += `<line x1="52" y1="${yy}" x2="144" y2="${yy}" stroke="${C.stoneDark}" stroke-width=".6" opacity=".55"/>`; return o })() +
  gableRoof({ x: 52, y: GY, w: 92, d: 44, h: 40, rh: 22, roof: C.slate, dark: C.slateDark, light: C.slateLight, gable: C.stoneSide }) +
  // chimney
  box({ x: 120, y: GY - 58, w: 12, d: 10, h: 30, front: C.stoneDark, side: '#615a50', top: '#3a342d' }) +
  smoke(128, GY - 92) +
  // glowing forge door
  `<path d="M70 ${GY} V${GY - 18} a10 10 0 0 1 20 0 V${GY}z" fill="${C.glow}" stroke="${C.outline}"/>` +
  `<path d="M74 ${GY} V${GY - 14} a6 6 0 0 1 12 0 V${GY}z" fill="#ff7a2a"><animate attributeName="opacity" values="1;.6;1" dur="1.3s" repeatCount="indefinite"/></path>` +
  win(108, GY - 26) +
  // anvil
  `<path d="M160 ${GY - 14} h22 l-4 5 h-4 v5 h4 v4 h-14 v-4 h4 v-5 h-4 z" fill="#4a4d52" stroke="${C.outline}"/>` +
  `<rect x="162" y="${GY - 2}" width="14" height="4" fill="${C.woodSide}"/>` +
  barrel(30, GY + 2) + `<path d="M186 ${GY - 22} l10 -6 l2 3 l-10 6z" fill="#5b3a1e"/>`)

sprite('market',
  shadow(GX + 8, GY - 6, 100, 22) +
  (() => {
    let o = ''
    const stall = (x, y, c1, c2) => {
      let s = box({ x, y, w: 46, d: 26, h: 14, front: C.wood, side: C.woodSide, top: '#c49b62' })
      s += `<rect x="${x + 1}" y="${y - 40}" width="3" height="40" fill="${C.timberDark}"/><rect x="${x + 42}" y="${y - 40}" width="3" height="40" fill="${C.timberDark}"/>`
      // striped awning
      for (let i = 0; i < 6; i++) {
        s += poly([[x - 4 + i * 9, y - 36], [x + 5 + i * 9, y - 36], [x + 5 + i * 9 + 16, y - 50], [x - 4 + i * 9 + 16, y - 50]], i % 2 ? c2 : c1, `stroke="${C.outline}" stroke-width=".6"`)
        s += `<path d="M${x - 4 + i * 9} ${y - 36} q4.5 5 9 0" fill="${i % 2 ? c2 : c1}" stroke="${C.outline}" stroke-width=".6"/>`
      }
      // goods
      s += `<circle cx="${x + 10}" cy="${y - 16}" r="3.5" fill="#d9453a"/><circle cx="${x + 17}" cy="${y - 16}" r="3.5" fill="#e8a23a"/><circle cx="${x + 24}" cy="${y - 16}" r="3.5" fill="#86b04a"/>`
      s += `<rect x="${x + 30}" y="${y - 20}" width="10" height="5" fill="#e6d3a6" stroke="${C.outline}" stroke-width=".5"/>`
      return s
    }
    o += stall(30, GY - 22, '#b8382a', '#f1e6cc')
    o += stall(122, GY - 30, '#3a5f99', '#f1e6cc')
    o += stall(76, GY + 2, '#d59a22', '#f1e6cc')
    o += barrel(26, GY + 2) + barrel(38, GY + 4) + crate(186, GY + 2, 11) + crate(198, GY - 6, 9) + sack(176, GY + 4)
    return o
  })())

sprite('manor',
  shadow(GX + 14, GY - 10, 104, 24) +
  tower({ cx: 46, y: GY + 2, r: 14, h: 64, roof: C.slate, roofDark: C.slateDark, rh: 30, id: 'mt1' }) +
  box({ x: 56, y: GY, w: 116, d: 50, h: 58, front: C.plaster, side: C.plasterSide }) +
  `<g stroke="${C.timber}" stroke-width="2.6">` +
  [56, 85, 114, 143, 172].map(x => `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 58}"/>`).join('') +
  `<line x1="56" y1="${GY - 29}" x2="172" y2="${GY - 29}"/></g>` +
  gableRoof({ x: 56, y: GY, w: 116, d: 50, h: 58, rh: 30, roof: C.slate, dark: C.slateDark, light: C.slateLight, gable: C.plasterSide, lines: 5 }) +
  // dormer
  box({ x: 104, y: GY - 66, w: 20, d: 8, h: 12, front: C.plaster, side: C.plasterSide }) +
  poly([[101, GY - 77], [127, GY - 77], [114, GY - 90]], C.slate, `stroke="${C.outline}"`) + win(110, GY - 76, 8, 8, true) +
  door(105, GY, 18, 22, '#5a2e14') + win(64, GY - 20) + win(92, GY - 20, 7, 8, true) + win(130, GY - 20) + win(156, GY - 20) +
  win(64, GY - 48) + win(92, GY - 48) + win(130, GY - 48, 7, 8, true) + win(156, GY - 48) +
  tower({ cx: 194, y: GY - 10, r: 13, h: 70, roof: C.slate, roofDark: C.slateDark, rh: 30, id: 'mt2' }) +
  flag(194, GY - 108, '#e0b23a', 20) + `<rect x="100" y="${GY + 2}" width="28" height="4" fill="#c9c0ae" stroke="${C.outline}" stroke-width=".6"/>`)

sprite('rampart',
  shadow(GX + 10, GY - 6, 90, 18) +
  // wall stubs left and right of the gate
  box({ x: 4, y: GY - 4, w: 66, d: 18, h: 30, front: C.stone, side: C.stoneSide, top: C.stoneTop }) +
  box({ x: 166, y: GY - 4, w: 66, d: 18, h: 30, front: C.stone, side: C.stoneSide, top: C.stoneTop }) +
  tower({ cx: 78, y: GY + 4, r: 17, h: 68, crenel: true, id: 'rt1' }) +
  tower({ cx: 162, y: GY + 4, r: 17, h: 68, crenel: true, id: 'rt2' }) +
  box({ x: 92, y: GY, w: 56, d: 26, h: 52, front: C.stone, side: C.stoneSide, top: C.stoneTop }) +
  (() => { let o = ''; for (let i = 0; i < 4; i++) o += `<rect x="${94 + i * 14}" y="${GY - 58}" width="8" height="7" fill="${C.stone}" stroke="${C.outline}" stroke-width="1"/>`; return o })() +
  `<path d="M106 ${GY} V${GY - 26} a14 14 0 0 1 28 0 V${GY}z" fill="#2a1d12" stroke="${C.outline}"/>` +
  (() => { let o = ''; for (let x = 109; x < 134; x += 5) o += `<line x1="${x}" y1="${GY - 34}" x2="${x}" y2="${GY - 12}" stroke="#6b6156" stroke-width="1.6"/>`; return o })() +
  `<line x1="106" y1="${GY - 20}" x2="134" y2="${GY - 20}" stroke="#6b6156" stroke-width="1.4"/>` +
  flag(78, GY - 74, '#a3231a', 18) + flag(162, GY - 74, '#a3231a', 18))

sprite('sawmill',
  shadow(GX + 10, GY - 6, 96, 20) +
  tree(196, GY - 26, 0.9, 'pine') + tree(212, GY - 6, 0.8, 'pine') +
  box({ x: 64, y: GY - 6, w: 88, d: 42, h: 34, front: C.wood, side: C.woodSide }) +
  (() => { let o = ''; for (let yy = GY - 12; yy > GY - 40; yy -= 6) o += `<line x1="64" y1="${yy}" x2="152" y2="${yy}" stroke="${C.woodSide}" stroke-width=".9"/>`; return o })() +
  gableRoof({ x: 64, y: GY - 6, w: 88, d: 42, h: 34, rh: 22, roof: C.shingle, dark: C.shingleDark, light: C.shingleLight, gable: C.woodSide }) +
  door(98, GY - 6, 16, 22) + win(76, GY - 28) + win(132, GY - 28) +
  logPile(60, GY + 6) +
  // saw horse with a log and a saw
  `<g stroke="${C.timberDark}" stroke-width="2.4"><line x1="160" y1="${GY + 2}" x2="170" y2="${GY - 14}"/><line x1="180" y1="${GY + 2}" x2="170" y2="${GY - 14}"/></g>` +
  `<rect x="150" y="${GY - 20}" width="40" height="8" rx="3" fill="#8d5f33" stroke="${C.outline}"/>` +
  `<path d="M168 ${GY - 34} l14 16 l3 -2 l-14 -16z" fill="#cfd4d8" stroke="${C.outline}" stroke-width=".8"/>` +
  `<ellipse cx="34" cy="${GY - 2}" rx="8" ry="3.5" fill="#d9b27a" stroke="${C.outline}"/><path d="M26 ${GY - 2} v4 a8 3.5 0 0 0 16 0 v-4" fill="#8d5f33" stroke="${C.outline}"/>` +
  `<line x1="34" y1="${GY - 3}" x2="40" y2="${GY - 16}" stroke="#5b3a1e" stroke-width="2"/><path d="M38 ${GY - 18} l6 2 l-2 5 l-6 -2z" fill="#9aa0a6" stroke="${C.outline}" stroke-width=".6"/>`)

sprite('quarry',
  shadow(GX, GY - 10, 100, 26, 0.18) +
  // the pit, dug in steps
  `<ellipse cx="110" cy="${GY - 16}" rx="88" ry="30" fill="#a8653a" stroke="${C.outline}" stroke-width="1.2"/>` +
  `<ellipse cx="112" cy="${GY - 12}" rx="68" ry="22" fill="#8e4f2b"/>` +
  `<ellipse cx="114" cy="${GY - 8}" rx="46" ry="14" fill="#77401f"/>` +
  `<ellipse cx="116" cy="${GY - 5}" rx="24" ry="7" fill="#5f3016"/>` +
  `<path d="M40 ${GY - 30} q30 -8 60 -2" stroke="#c98557" stroke-width="2" fill="none" opacity=".7"/>` +
  // drying shed with bricks
  box({ x: 150, y: GY - 34, w: 50, d: 26, h: 4, front: '#b0703e', side: '#8a5530', top: '#c4834e' }) +
  `<rect x="152" y="${GY - 62}" width="3" height="28" fill="${C.timberDark}"/><rect x="196" y="${GY - 62}" width="3" height="28" fill="${C.timberDark}"/>` +
  poly([[146, GY - 58], [204, GY - 58], [204 + 16, GY - 70], [146 + 16, GY - 70]], C.thatch, `stroke="${C.outline}"`) +
  (() => { let o = ''; for (let r = 0; r < 3; r++) for (let c = 0; c < 4; c++) o += `<rect x="${156 + c * 10 + r * 2}" y="${GY - 40 - r * 5}" width="9" height="5" fill="#c4683a" stroke="#6a3216" stroke-width=".6"/>`; return o })() +
  // wheelbarrow and shovel
  `<path d="M40 ${GY - 4} h22 l-4 9 h-16z" fill="${C.wood}" stroke="${C.outline}"/><circle cx="66" cy="${GY + 6}" r="4" fill="none" stroke="${C.outline}" stroke-width="1.6"/>` +
  `<path d="M44 ${GY - 6} q8 -6 16 0" fill="#b5653a"/><line x1="40" y1="${GY - 2}" x2="30" y2="${GY + 4}" stroke="${C.timberDark}" stroke-width="2"/>` +
  `<line x1="96" y1="${GY - 30}" x2="104" y2="${GY - 54}" stroke="${C.timberDark}" stroke-width="2"/><path d="M92 ${GY - 32} l8 2 l-3 8 l-7 -3z" fill="#9aa0a6" stroke="${C.outline}" stroke-width=".6"/>`)

sprite('mine',
  shadow(GX + 10, GY - 10, 104, 24) +
  // rocky hill
  poly([[14, GY], [40, GY - 58], [78, GY - 96], [120, GY - 110], [160, GY - 88], [198, GY - 52], [226, GY]], '#8f897d', `stroke="#4c463d" stroke-width="1.2"`) +
  poly([[120, GY - 110], [160, GY - 88], [198, GY - 52], [226, GY], [150, GY]], '#746e63') +
  poly([[40, GY - 58], [78, GY - 96], [120, GY - 110], [92, GY - 70]], '#aaa497') +
  `<path d="M60 ${GY - 40} l12 -6 M150 ${GY - 70} l10 4 M176 ${GY - 30} l12 -4" stroke="#4c463d" stroke-width="1.2"/>` +
  `<path d="M30 ${GY - 30} q10 -8 20 -2 M170 ${GY - 94} q6 -6 14 -2" stroke="#5f8d3c" stroke-width="5" stroke-linecap="round" fill="none"/>` +
  // timbered entrance
  `<path d="M92 ${GY} V${GY - 36} a24 22 0 0 1 48 0 V${GY}z" fill="#1d150e" stroke="${C.outline}"/>` +
  `<rect x="88" y="${GY - 46}" width="6" height="46" fill="${C.wood}" stroke="${C.outline}"/><rect x="138" y="${GY - 46}" width="6" height="46" fill="${C.wood}" stroke="${C.outline}"/>` +
  `<rect x="84" y="${GY - 52}" width="64" height="8" fill="${C.wood}" stroke="${C.outline}"/>` +
  // rails and a cart full of ore
  `<g stroke="#4a3220" stroke-width="2"><line x1="104" y1="${GY}" x2="88" y2="${GY + 14}"/><line x1="128" y1="${GY}" x2="134" y2="${GY + 14}"/></g>` +
  `<g stroke="#6b5a48" stroke-width="2">${[0, 5, 10].map(i => `<line x1="${98 - i * 0.6}" y1="${GY + 3 + i}" x2="${130 + i * 0.3}" y2="${GY + 3 + i}"/>`).join('')}</g>` +
  `<path d="M96 ${GY - 6} h36 l-4 14 h-28z" fill="#5d5f63" stroke="${C.outline}"/>` +
  `<circle cx="104" cy="${GY - 8}" r="5" fill="#7d8188"/><circle cx="114" cy="${GY - 10}" r="6" fill="#6a6e75"/><circle cx="124" cy="${GY - 8}" r="5" fill="#8b9097"/>` +
  `<circle cx="104" cy="${GY + 9}" r="3" fill="#2a2a2a"/><circle cx="126" cy="${GY + 9}" r="3" fill="#2a2a2a"/>` +
  // ore heap
  `<path d="M160 ${GY + 4} q14 -22 30 0z" fill="#6a6e75" stroke="${C.outline}"/><circle cx="170" cy="${GY - 4}" r="2" fill="#a9b6c2"/><circle cx="178" cy="${GY - 2}" r="2" fill="#a9b6c2"/>` +
  `<line x1="56" y1="${GY + 2}" x2="64" y2="${GY - 20}" stroke="${C.timberDark}" stroke-width="2"/><path d="M58 ${GY - 22} q8 -6 14 2 q-8 -2 -14 -2z" fill="#9aa0a6" stroke="${C.outline}" stroke-width=".6"/>`)

sprite('storehouse',
  shadow(GX + 14, GY - 8, 100, 22) +
  box({ x: 46, y: GY, w: 120, d: 56, h: 46, front: C.wood, side: C.woodSide }) +
  (() => { let o = ''; for (let x = 52; x < 166; x += 7) o += `<line x1="${x}" y1="${GY}" x2="${x}" y2="${GY - 46}" stroke="${C.woodSide}" stroke-width=".8"/>`; return o })() +
  `<rect x="46" y="${GY - 48}" width="120" height="5" fill="${C.timber}" stroke="${C.outline}" stroke-width=".8"/>` +
  gableRoof({ x: 46, y: GY, w: 120, d: 56, h: 46, rh: 30, roof: C.shingle, dark: C.shingleDark, light: C.shingleLight, gable: C.woodSide, lines: 6 }) +
  // big double door
  `<rect x="88" y="${GY - 32}" width="36" height="32" fill="#4a2d17" stroke="${C.outline}"/>` +
  `<path d="M88 ${GY - 32} l18 32 M106 ${GY - 32} l-18 32 M106 ${GY - 32} l18 32 M124 ${GY - 32} l-18 32" stroke="${C.wood}" stroke-width="2"/>` +
  `<line x1="106" y1="${GY - 32}" x2="106" y2="${GY}" stroke="${C.outline}"/>` +
  // hoist beam
  `<rect x="100" y="${GY - 62}" width="12" height="10" fill="#3a2614"/><line x1="106" y1="${GY - 74}" x2="106" y2="${GY - 54}" stroke="${C.timberDark}" stroke-width="3"/>` +
  crate(18, GY + 2, 12) + crate(32, GY + 4, 10) + crate(22, GY - 9, 10) + sack(176, GY + 2) + sack(186, GY + 4, '#cdb98a') + barrel(200, GY))

sprite('granary',
  shadow(GX + 10, GY - 6, 96, 20) +
  // round granary
  tower({ cx: 82, y: GY, r: 34, h: 52, body: '#d8c39a', dark: '#a8916a', roof: C.thatch, roofDark: C.thatchDark, rh: 44, id: 'gt1' }) +
  door(74, GY + 6, 16, 22, '#6b4426') +
  // small barn
  box({ x: 128, y: GY + 2, w: 66, d: 36, h: 28, front: '#a7402a', side: '#7e2f1b' }) +
  `<path d="M146 ${GY + 2} V${GY - 18} h30 V${GY + 2}" fill="#5a2012" stroke="${C.outline}"/><path d="M146 ${GY - 18} l30 20 m0 -20 l-30 20" stroke="#efe2c4" stroke-width="1.6"/>` +
  gableRoof({ x: 128, y: GY + 2, w: 66, d: 36, h: 28, rh: 20, roof: C.thatch, dark: C.thatchDark, light: C.thatchLight, gable: '#7e2f1b' }) +
  sack(30, GY + 4) + sack(40, GY + 6, '#cdb98a') + sack(34, GY - 6) +
  `<path d="M200 ${GY + 4} q10 -20 22 0z" fill="${C.thatchLight}" stroke="${C.thatchDark}"/>`)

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
