<script setup lang="ts">
import { BUILDING_ORDER } from '~/utils/village'
import { formatDuration } from '~/utils/format'
import { distance } from '~/utils/map'
import { totalUnits, travelSeconds } from '~/utils/army'

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const { village, busy, act } = useVillageState()
const villageId = computed(() => Number(route.params.id))
const kind = ref<'attack' | 'support'>(route.query.kind === 'support' ? 'support' : 'attack')
const targetX = ref<number | null>(route.query.x !== undefined ? Number(route.query.x) : null)
const targetY = ref<number | null>(route.query.y !== undefined ? Number(route.query.y) : null)
const counts = reactive<Record<string, number | null>>({})

// Trebuchets aim at one building of the target; the Keep unless the player picks another.
const siegeTarget = ref('keep')
const withTrebuchets = computed(() => kind.value === 'attack' && (counts.trebuchet ?? 0) > 0)

const available = computed(() => (village.value?.units ?? []).filter(u => u.home > 0))

const chosen = computed(() => {
  const out: Record<string, number> = {}
  for (const u of available.value) {
    const n = Math.floor(counts[u.key] ?? 0)
    if (n > 0) out[u.key] = Math.min(n, u.home)
  }
  return out
})

const tiles = computed(() => {
  const v = village.value
  if (!v || targetX.value == null || targetY.value == null) return null
  return distance(v.x, v.y, targetX.value, targetY.value)
})

const travel = computed(() => {
  if (tiles.value == null || !village.value) return 0
  return travelSeconds(chosen.value, village.value.units, tiles.value)
})

const canSend = computed(() => !busy.value && totalUnits(chosen.value) > 0 && targetX.value != null && targetY.value != null)

function all() {
  for (const u of available.value) counts[u.key] = u.home
}

async function send() {
  if (!canSend.value) return
  const ok = await act('/commands', {
    method: 'POST',
    body: { kind: kind.value, x: targetX.value, y: targetY.value, units: chosen.value, siegeTarget: withTrebuchets.value ? siegeTarget.value : null },
  })
  if (ok) await router.push(`/village/${villageId.value}/troops`)
}
</script>

<template>
  <section v-if="village" class="send-page">
    <p><NuxtLink :to="`/village/${village.id}/troops`">← {{ t('village.troops') }}</NuxtLink></p>
    <h1>{{ t('army.sendTroops') }}</h1>

    <form class="send-form" @submit.prevent="send">
      <div class="kind" role="radiogroup">
        <label :class="{ active: kind === 'attack' }"><input v-model="kind" type="radio" value="attack" /> {{ t('army.kind.attack') }}</label>
        <label :class="{ active: kind === 'support' }"><input v-model="kind" type="radio" value="support" /> {{ t('army.kind.support') }}</label>
      </div>

      <fieldset class="target">
        <legend>{{ t('army.target') }}</legend>
        <input v-model.number="targetX" type="number" inputmode="numeric" min="0" placeholder="x" aria-label="x" />
        <input v-model.number="targetY" type="number" inputmode="numeric" min="0" placeholder="y" aria-label="y" />
        <span v-if="tiles != null" class="muted">{{ t('map.distance', { n: tiles.toFixed(1) }) }}</span>
      </fieldset>

      <p v-if="!available.length" class="muted">{{ t('village.noTroops') }}</p>
      <template v-else>
        <ul class="send-units">
          <li v-for="u in available" :key="u.key">
            <GameIcon :name="`unit.${u.key}`" :size="32" :label="t(`units.${u.key}.name`)" />
            <span class="name">{{ t(`units.${u.key}.name`) }}</span>
            <input v-model.number="counts[u.key]" type="number" min="0" :max="u.home" inputmode="numeric" :aria-label="t(`units.${u.key}.name`)" />
            <button type="button" class="link" @click="counts[u.key] = u.home">({{ u.home }})</button>
          </li>
        </ul>
        <button type="button" class="link" @click="all">{{ t('army.allUnits') }}</button>
      </template>

      <label v-if="withTrebuchets" class="siege-target">
        {{ t('army.siegeTarget') }}
        <select v-model="siegeTarget">
          <option v-for="b in BUILDING_ORDER" :key="b" :value="b">{{ t(`buildings.${b}.name`) }}</option>
        </select>
      </label>

      <p v-if="travel" class="travel">⏱ {{ t('army.travelTime', { time: formatDuration(travel) }) }}</p>
      <button type="submit" :disabled="!canSend">{{ kind === 'attack' ? t('army.sendAttack') : t('army.sendSupport') }}</button>
    </form>
  </section>
</template>

<style scoped>
.send-form { display: grid; gap: .9rem; }
.kind { display: flex; gap: .5rem; }
.kind label { flex: 1; text-align: center; padding: .5rem; border: 2px solid var(--line); border-radius: 6px; cursor: pointer; }
.kind label.active { border-color: var(--accent); background: var(--accent); color: var(--accent-ink); }
.kind input { position: absolute; opacity: 0; pointer-events: none; }
.target { display: flex; gap: .5rem; align-items: center; border: none; padding: 0; margin: 0; flex-wrap: wrap; }
.target legend { padding: 0; margin-bottom: .3rem; font-weight: 600; }
.target input { width: 5rem; }
.siege-target { display: flex; gap: .5rem; align-items: center; flex-wrap: wrap; margin: .5rem 0; }
.send-units { list-style: none; padding: 0; margin: 0; display: grid; }
.send-units li { display: flex; align-items: center; gap: .5rem; padding: .35rem 0; }
.send-units li + li { border-top: 1px solid var(--line); }
.send-units .name { flex: 1; }
.send-units input { width: 5.5rem; }
.send-units .link { min-width: 3.4rem; text-align: right; }
.travel { margin: 0; font-weight: 600; }
</style>
