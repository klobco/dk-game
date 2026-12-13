<script setup lang="ts">
import { suggestText, splitLast, type Suggestion, type SuggestKind } from '~/utils/suggest'

// A text field that suggests players, villages or tribes once a few letters are typed.
// With `multiple`, the text is a comma-separated list and only the last name is completed.
const props = withDefaults(defineProps<{
  kind: SuggestKind
  multiple?: boolean
  minChars?: number
  near?: { x: number; y: number } | null
  placeholder?: string
  maxlength?: number | string
  required?: boolean
  ariaLabel?: string
}>(), { multiple: false, minChars: 3, near: null, placeholder: undefined, maxlength: undefined, required: false, ariaLabel: undefined })

const model = defineModel<string>({ default: '' })
const emit = defineEmits<{ pick: [Suggestion] }>()

const { t } = useI18n()
const displayName = useVillageName()
const state = useVillageState()
const worldId = computed(() => state.village.value?.worldId ?? null)

const items = ref<Suggestion[]>([])
const open = ref(false)
const active = ref(-1)
const listId = `suggest-${Math.random().toString(36).slice(2, 9)}`
let timer: ReturnType<typeof setTimeout> | undefined
let seq = 0

const termOf = (value: string) => (props.multiple ? splitLast(value).last : value).trim()
const isCoord = (s: string) => /^\d{1,4}\s*[|,;: ]\s*\d{1,4}$/.test(s)

async function fetchNow(q: string) {
  const mine = ++seq
  if (worldId.value == null) return
  try {
    const query = new URLSearchParams({ kind: props.kind, q })
    if (props.near) { query.set('x', String(props.near.x)); query.set('y', String(props.near.y)) }
    const res = await api<Suggestion[]>(`/api/worlds/${worldId.value}/suggest?${query}`)
    if (mine !== seq) return
    // In a list, leave out names already written.
    const taken = props.multiple
      ? new Set(splitLast(model.value).head.split(/[,;]/).map(n => n.trim().toLowerCase()).filter(Boolean))
      : new Set<string>()
    items.value = res.filter(s => !taken.has(suggestText(s).toLowerCase()))
    active.value = items.value.length ? 0 : -1
    open.value = items.value.length > 0
  } catch {
    if (mine === seq) { items.value = []; open.value = false }
  }
}

function onInput(e: Event) {
  const value = (e.target as HTMLInputElement).value
  model.value = value
  clearTimeout(timer)
  // The model reaches the parent and back only after a render, so read the field itself.
  const q = termOf(value)
  if (q.length < props.minChars && !(props.kind === 'village' && isCoord(q))) {
    seq++
    items.value = []
    open.value = false
    return
  }
  timer = setTimeout(() => fetchNow(q), 180)
}

function pick(s: Suggestion) {
  const text = suggestText(s)
  if (props.multiple) {
    const { head } = splitLast(model.value)
    model.value = `${head}${text}, `
  } else {
    model.value = props.kind === 'village' ? label(s) : text
  }
  open.value = false
  items.value = []
  emit('pick', s)
}

function onKey(e: KeyboardEvent) {
  if (!open.value || !items.value.length) return
  if (e.key === 'ArrowDown') { e.preventDefault(); active.value = (active.value + 1) % items.value.length }
  else if (e.key === 'ArrowUp') { e.preventDefault(); active.value = (active.value - 1 + items.value.length) % items.value.length }
  else if (e.key === 'Enter' && active.value >= 0) { e.preventDefault(); pick(items.value[active.value]!) }
  else if (e.key === 'Escape') { open.value = false }
}

function onBlur() {
  // Let a click on a suggestion land first.
  setTimeout(() => { open.value = false }, 150)
}

function label(s: Suggestion) {
  if (s.kind === 'village') return `${displayName(s.name, s.bonus)} (${s.x}|${s.y})`
  if (s.kind === 'tribe') return `[${s.tag}] ${s.name}`
  return s.name
}

function detail(s: Suggestion) {
  if (s.kind === 'village') return s.playerName ?? t('map.abandoned')
  if (s.kind === 'player' && s.tag) return `[${s.tag}]`
  return ''
}

onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <span class="suggest">
    <input
      :value="model" type="text" autocomplete="off" role="combobox" :aria-expanded="open" :aria-controls="listId"
      :aria-activedescendant="open && active >= 0 ? `${listId}-${active}` : undefined"
      :aria-autocomplete="'list'" :aria-label="ariaLabel" :placeholder="placeholder" :maxlength="maxlength"
      :required="required" @input="onInput" @keydown="onKey" @blur="onBlur" @focus="items.length && (open = true)"
    >
    <ul v-if="open" :id="listId" class="suggest-list" role="listbox">
      <li
        v-for="(s, i) in items" :id="`${listId}-${i}`" :key="`${s.kind}-${s.id}`" role="option"
        :aria-selected="i === active" :class="{ active: i === active }"
        @mousedown.prevent="pick(s)" @mousemove="active = i"
      >
        <span class="main">{{ label(s) }}</span>
        <small v-if="detail(s)" class="muted">{{ detail(s) }}</small>
      </li>
    </ul>
  </span>
</template>

<style scoped>
.suggest { position: relative; display: inline-block; width: 100%; max-width: 100%; }
.suggest > input { width: 100%; box-sizing: border-box; }
.suggest-list {
  position: absolute; z-index: 40; left: 0; right: 0; top: calc(100% + 3px); min-width: 14rem;
  list-style: none; margin: 0; padding: .25rem; background: var(--panel); border: 1px solid var(--line-strong);
  border-radius: var(--radius-sm); box-shadow: var(--shadow);
}
.suggest-list li {
  display: flex; align-items: center; gap: .45rem; padding: .45rem .55rem; border-radius: 6px; cursor: pointer;
  font-size: .95rem; color: var(--ink);
}
.suggest-list li + li { border-top: 1px solid var(--line); }
.suggest-list li.active { background: var(--panel-2); }
.suggest-list .main { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.suggest-list small { white-space: nowrap; }
</style>
