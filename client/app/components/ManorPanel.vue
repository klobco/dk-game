<script setup lang="ts">
import { RESOURCE_KEYS, type Resources } from '~/utils/resources'

interface ManorView {
  manorLevel: number
  crownsMinted: number
  crownsFree: number
  claims: number
  nextEnvoyCrowns: number
  crownCost: Resources
  canMint: number
}

// Manor: mint gold crowns. Crowns belong to the player; the Nth envoy needs N of them and a dead envoy
// gives its crowns back. Envoys are trained below with the usual recruit panel.
const { t } = useI18n()
const { village, current, load: reloadVillage } = useVillageState()
const view = ref<ManorView | null>(null)
const error = ref<unknown>(null)
const working = ref(false)
const count = ref<number | null>(1)

const base = computed(() => `/api/villages/${village.value?.id}/manor`)

async function load() {
  try {
    view.value = await api<ManorView>(base.value)
    error.value = null
  } catch (e) {
    error.value = e
  }
}

async function mint() {
  working.value = true
  try {
    view.value = await api<ManorView>(`${base.value}/mint`, { method: 'POST', body: { count: count.value } })
    error.value = null
    count.value = 1
    await reloadVillage()
  } catch (e) {
    error.value = e
  } finally {
    working.value = false
  }
}

// Resources tick up on the client, so compute how many crowns are affordable now.
const affordable = computed(() => {
  const v = view.value
  if (!v || !current.value) return 0
  return Math.max(0, Math.floor(Math.min(...RESOURCE_KEYS.map(r => current.value![r] / v.crownCost[r]))))
})

// Recruiting or losing envoys changes the crowns; reload when the village's envoys change.
watch(() => {
  const envoy = village.value?.units.find(u => u.key === 'envoy')
  return `${envoy?.home}/${envoy?.training}`
}, load)

onMounted(load)
</script>

<template>
  <section class="manor">
    <FormErrors :error="error" />
    <div v-if="view" class="crowns">
      <GameIcon name="item.crown" :size="40" />
      <div>
        <strong class="big">{{ t('manor.crownsFree', { count: view.crownsFree }) }}</strong>
        <div class="muted">{{ t('manor.nextEnvoy', { count: view.nextEnvoyCrowns }) }}</div>
      </div>
    </div>
    <p class="muted">{{ t('manor.explain') }}</p>
    <p v-if="view" class="muted">{{ t('manor.claims', { envoys: view.claims, minted: view.crownsMinted }) }}</p>

    <form v-if="view" class="mint" @submit.prevent="mint">
      <h3>{{ t('manor.mintTitle') }}</h3>
      <div class="costs">
        <span>{{ t('manor.perCrown') }}:</span>
        <span v-for="r in RESOURCE_KEYS" :key="r" :class="{ short: current && current[r] < view.crownCost[r] }">
          <GameIcon :name="`resource.${r}`" :size="20" /> {{ view.crownCost[r].toLocaleString() }}
        </span>
      </div>
      <div class="row">
        <input v-model.number="count" type="number" min="1" :max="Math.max(1, affordable)" class="count" :aria-label="t('manor.count')">
        <button type="button" class="link" @click="count = Math.max(1, affordable)">({{ affordable }})</button>
        <button type="submit" :disabled="working || !count || count > affordable">{{ t('manor.mint') }}</button>
      </div>
    </form>
  </section>
</template>

<style scoped>
.manor h3 { margin: 1rem 0 .4rem; }
.crowns { display: flex; align-items: center; gap: .75rem; padding: .6rem; border: 1px solid var(--line); border-radius: 6px; background: var(--panel); margin: .5rem 0; }
.big { font-size: 1.2rem; }
.costs { display: flex; flex-wrap: wrap; gap: .2rem .7rem; align-items: center; }
.row { display: flex; gap: .5rem; align-items: center; margin-top: .5rem; }
.count { width: 5rem; }
.short { color: var(--danger); }
</style>
