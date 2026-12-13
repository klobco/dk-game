<script setup lang="ts">
import { parseCoords, type Suggestion } from '~/utils/suggest'

// Picks a target village by player name, village name or coordinates, with suggestions.
// The X/Y fields stay editable; the line below names the village standing there.
const props = defineProps<{ near?: { x: number; y: number } | null }>()
const x = defineModel<number | null>('x', { default: null })
const y = defineModel<number | null>('y', { default: null })

const { t } = useI18n()
const displayName = useVillageName()
const state = useVillageState()
const text = ref('')
const found = ref<Suggestion | null | undefined>(undefined)
let timer: ReturnType<typeof setTimeout> | undefined
let seq = 0

function onPick(s: Suggestion) {
  x.value = s.x
  y.value = s.y
  found.value = s
}

// Typing "500|500" into the search box fills the coordinates directly.
watch(text, (v) => {
  const c = parseCoords(v)
  if (c) { x.value = c.x; y.value = c.y }
})

// Name the village at the coordinates, whoever set them (map link, typing, a pick).
watch([x, y], ([nx, ny]) => {
  clearTimeout(timer)
  if (nx == null || ny == null || Number.isNaN(nx) || Number.isNaN(ny)) { found.value = undefined; return }
  if (found.value && found.value.x === nx && found.value.y === ny) return
  const mine = ++seq
  timer = setTimeout(async () => {
    const worldId = state.village.value?.worldId
    if (worldId == null) return
    try {
      const res = await api<Suggestion[]>(`/api/worlds/${worldId}/suggest?kind=village&q=${encodeURIComponent(`${nx}|${ny}`)}`)
      if (mine === seq) found.value = res[0] ?? null
    } catch {
      if (mine === seq) found.value = undefined
    }
  }, 250)
}, { immediate: true })

onBeforeUnmount(() => clearTimeout(timer))
</script>

<template>
  <div class="target-picker">
    <NameSuggest
      v-model="text" kind="village" :min-chars="3" :near="props.near"
      :placeholder="t('target.search')" :aria-label="t('target.search')" @pick="onPick"
    />
    <span class="xy">
      <label>X <input v-model.number="x" type="number" inputmode="numeric" min="0" class="coord" aria-label="x"></label>
      <label>Y <input v-model.number="y" type="number" inputmode="numeric" min="0" class="coord" aria-label="y"></label>
    </span>
    <small v-if="found" class="found">
      ✔ <strong>{{ displayName(found.name, found.bonus) }}</strong> ({{ found.x }}|{{ found.y }})
      · {{ found.playerName ?? t('map.abandoned') }}
    </small>
    <small v-else-if="found === null" class="found none">{{ t('target.noVillage') }}</small>
  </div>
</template>

<style scoped>
.target-picker { display: grid; gap: .4rem; max-width: 30rem; }
.xy { display: flex; gap: .8rem; align-items: center; flex-wrap: wrap; }
.xy label { display: flex; gap: .35rem; align-items: center; font-weight: 600; }
.coord { width: 5.5rem; }
.found { color: var(--muted); }
.found strong { color: var(--ink); }
.found.none { color: var(--danger); }
</style>
