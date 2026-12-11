// Message tags (BBCode-like). The parser builds a tree that MessageBody.vue renders with components, so the text
// is never inserted as HTML. Anything that is not a known, well-formed tag stays as plain text.

export type StyleTag = 'b' | 'i' | 'u' | 's'
export type TagNode =
  | { type: 'text'; text: string }
  | { type: StyleTag; children: TagNode[] }
  | { type: 'quote'; author: string | null; children: TagNode[] }
  | { type: 'coord'; x: number; y: number }
  | { type: 'player'; name: string }
  | { type: 'tribe'; name: string }
  | { type: 'report'; token: string }

const STYLE = ['b', 'i', 'u', 's']
// Tags whose content is a value (a name, coordinates), not more message text.
const VALUE = ['coord', 'player', 'tribe', 'report']
const TAG = /\[(\/?)(b|i|u|s|quote|coord|player|tribe|report)(?:=([^\][\n]{1,40}))?\]/gi
const COORD = /^\s*(\d{1,4})\s*\|\s*(\d{1,4})\s*$/
const TOKEN = /^[0-9a-f]{40}$/

/** The tags offered on the toolbar, in order. */
export const TOOLBAR_TAGS = ['b', 'i', 'u', 's', 'quote', 'coord', 'player', 'tribe', 'report'] as const

interface Frame { tag: string; author: string | null; children: TagNode[]; raw: string }

export function parseTags(input: string): TagNode[] {
  const root: Frame = { tag: '', author: null, children: [], raw: '' }
  const stack: Frame[] = [root]
  const top = () => stack[stack.length - 1]!
  const text = (s: string) => {
    if (!s) return
    const list = top().children
    const last = list[list.length - 1]
    if (last?.type === 'text') last.text += s
    else list.push({ type: 'text', text: s })
  }

  let pos = 0
  TAG.lastIndex = 0
  let m: RegExpExecArray | null
  while ((m = TAG.exec(input))) {
    const [raw, slash, nameRaw, arg] = m
    const name = nameRaw!.toLowerCase()
    text(input.slice(pos, m.index))
    pos = m.index + raw.length

    if (!slash && VALUE.includes(name)) {
      // A value tag takes everything up to its closing tag; without one it is plain text.
      const close = input.toLowerCase().indexOf(`[/${name}]`, pos)
      const node = close >= 0 ? valueNode(name, input.slice(pos, close)) : null
      if (!node) {
        text(raw)
        continue
      }
      top().children.push(node)
      pos = close + name.length + 3
      TAG.lastIndex = pos
      continue
    }
    if (!slash && (STYLE.includes(name) || name === 'quote')) {
      if (stack.length > 20) { text(raw); continue }
      stack.push({ tag: name, author: name === 'quote' && arg ? arg.trim() : null, children: [], raw })
      continue
    }
    // A closing tag closes the nearest open tag of its kind; tags left open inside it are closed too.
    const at = stack.map(f => f.tag).lastIndexOf(name)
    if (!slash || at <= 0) {
      text(raw)
      continue
    }
    while (stack.length > at) close(stack)
  }
  text(input.slice(pos))
  // Unclosed tags at the end: show their opening as text and keep their content.
  while (stack.length > 1) {
    const f = stack.pop()!
    const parent = top().children
    parent.push({ type: 'text', text: f.raw }, ...f.children)
  }
  return merge(root.children)
}

function close(stack: Frame[]) {
  const f = stack.pop()!
  const parent = stack[stack.length - 1]!.children
  if (f.tag === 'quote') parent.push({ type: 'quote', author: f.author, children: merge(f.children) })
  else parent.push({ type: f.tag as StyleTag, children: merge(f.children) })
}

function merge(nodes: TagNode[]): TagNode[] {
  const out: TagNode[] = []
  for (const n of nodes) {
    const last = out[out.length - 1]
    if (n.type === 'text' && last?.type === 'text') last.text += n.text
    else if (n.type !== 'text' || n.text) out.push(n)
  }
  return out
}

function valueNode(name: string, value: string): TagNode | null {
  const v = value.trim()
  if (!v || v.length > 40) return null
  if (name === 'coord') {
    const c = COORD.exec(v)
    return c ? { type: 'coord', x: Number(c[1]), y: Number(c[2]) } : null
  }
  if (name === 'report') return TOKEN.test(v) ? { type: 'report', token: v } : null
  if (v.includes('\n')) return null
  return name === 'player' ? { type: 'player', name: v } : { type: 'tribe', name: v }
}

/** Coordinates ("x|y"), player names and tribe tags a set of messages mentions, for one lookup on the server. */
export function collectRefs(trees: TagNode[][]): { coords: string[]; players: string[]; tribes: string[] } {
  const coords = new Set<string>()
  const players = new Set<string>()
  const tribes = new Set<string>()
  const walk = (nodes: TagNode[]) => {
    for (const n of nodes) {
      if (n.type === 'coord') coords.add(`${n.x}|${n.y}`)
      else if (n.type === 'player') players.add(n.name)
      else if (n.type === 'tribe') tribes.add(n.name)
      else if ('children' in n) walk(n.children)
    }
  }
  trees.forEach(walk)
  return { coords: [...coords], players: [...players], tribes: [...tribes] }
}

/**
 * Wraps the selected text of a textarea in a tag. Returns the new text and where the cursor goes: after the opening
 * tag when nothing was selected, after the closing tag otherwise.
 */
export function wrapSelection(text: string, start: number, end: number, tag: string, arg?: string) {
  const open = `[${tag}${arg ? `=${arg}` : ''}]`
  const closeTag = `[/${tag}]`
  const selected = text.slice(start, end)
  const next = text.slice(0, start) + open + selected + closeTag + text.slice(end)
  const cursor = selected ? start + open.length + selected.length + closeTag.length : start + open.length
  return { text: next, cursor }
}

/** A quote of a message, ready to put in a reply. */
export function quoteOf(author: string | null, body: string) {
  return `[quote${author ? `=${author.replace(/[\][\n]/g, '')}` : ''}]${body}[/quote]\n`
}

export interface ResolvedVillage { id: number; name: string; x: number; y: number; playerId: number | null; playerName: string | null }
export interface ResolvedPlayer { id: number; name: string }
export interface ResolvedTribe { id: number; tag: string; name: string }
export interface ResolvedTags {
  villages: Record<string, ResolvedVillage>
  players: Record<string, ResolvedPlayer>
  tribes: Record<string, ResolvedTribe>
}
export const NO_TAGS: ResolvedTags = { villages: {}, players: {}, tribes: {} }
