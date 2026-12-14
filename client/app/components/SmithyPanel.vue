<script setup lang="ts">
import { RESOURCE_KEYS, canAfford, type Resources } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'

interface UnitTech {
  unit: string
  level: number
  maxLevel: number
  nextLevel: number | null
  nextCost: Resources | null
  nextSeconds: number | null
  smithyLevelNeeded: number | null
  blockedBy: string | null
}
interface Active { id: number; unit: string; targetLevel: number; startsAt: string; finishesAt: string }
interface SmithyView { smithyLevel: number; bonusPercent: number; active: Active | null; units: UnitTech[] }

// Smithy screen: research new units and upgrade them, one at a time. The server decides costs and times.
const { t, locale } = useI18n()
const { village, current, now, offset, busy, load: reloadVillage } = useVillageState()
const view = ref<SmithyView | null>(null)
const error = ref<unknown>(null)
const working = ref(false)

const base = computed(() => `/api/villages/${village.value?.id}/smithy`)

async function load() {
  try {
    view.value = await api<SmithyView>(base.value)
    error.value = null
  } catch (e) {
    error.value = e
  }
}

async function send(path: string, opts: Record<string, unknown>) {
  working.value = true
  try {
    view.value = await api<SmithyView>(path, opts)
    error.value = null
    await reloadVillage()
  } catch (e) {
    error.value = e
  } finally {
    working.value = false
  }
}

function research(unit: string) {
  return send(base.value, { method: 'POST', body: { unit } })
}

function cancel(id: number) {
  return send(`${base.value}/${id}`, { method: 'DELETE' })
}

const remaining = computed(() => (view.value?.active ? secondsUntil(view.value.active.finishesAt, now.value, offset.value) : 0))
const progress = computed(() => {
  const a = view.value?.active
  if (!a) return 0
  const total = (Date.parse(a.finishesAt) - Date.parse(a.startsAt)) / 1000
  return total > 0 ? Math.min(100, Math.max(0, 100 * (1 - remaining.value / total))) : 100
})

// Reload once the running research is done, so the next level shows.
watch(remaining, (left, before) => {
  if (left === 0 && before && before > 0) setTimeout(() => { load(); reloadVillage() }, 800)
})

function finishClock(iso: string) {
  return new Date(Date.parse(iso) - offset.value).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit' })
}

function affordable(u: UnitTech) {
  return !!u.nextCost && !!current.value && canAfford(current.value, u.nextCost)
}

// Resources are counted up on the client, so "not enough" can clear without a reload.
function canOrder(u: UnitTech) {
  if (busy.value || working.value || !u.nextLevel) return false
  if (u.blockedBy && u.blockedBy !== 'not_enough_resources') return false
  return affordable(u)
}

const bonus = computed(() => Math.round(view.value?.bonusPercent ?? 0))
onMounted(load)
</script>

<template>
  <section class="smithy">
    <h2>{{ t('smithy.title') }}</h2>
    <p class="muted">{{ t('smithy.intro', { bonus }) }}</p>
    <FormErrors :error="error" />

    <div v-if="view?.active" class="active">
      <GameIcon :name="`unit.${view.active.unit}`" :size="32" />
      <span>
        <strong>{{ t(`units.${view.active.unit}.name`) }}</strong>
        · {{ view.active.targetLevel === 1 ? t('smithy.research') : t('smithy.upgrade', { level: view.active.targetLevel }) }}
      </span>
      <strong>{{ formatDuration(remaining) }}</strong>
      <small class="muted">{{ t('smithy.finishesAt', { time: finishClock(view.active.finishesAt) }) }}</small>
      <button type="button" class="secondary" :disabled="working" @click="cancel(view.active.id)">{{ t('smithy.cancel') }}</button>
      <div class="progress"><span :style="{ transform: `scaleX(${progress / 100})` }" /></div>
    </div>
    <p v-else-if="view" class="muted">{{ t('smithy.none') }}</p>

    <div class="table-scroll" v-if="view">
      <table class="table">
        <thead>
          <tr><th>{{ t('smithy.unit') }}</th><th>{{ t('smithy.level') }}</th><th>{{ t('village.nextCost') }}</th><th /></tr>
        </thead>
        <tbody>
          <tr v-for="u in view.units" :key="u.unit">
            <td class="name">
              <GameIcon :name="`unit.${u.unit}`" :size="28" />
              {{ t(`units.${u.unit}.name`) }}
            </td>
            <td>
              <span v-if="u.level === 0" class="muted">{{ t('smithy.notResearched') }}</span>
              <span v-else class="pips" :title="`${u.level} / ${u.maxLevel}`">
                <span v-for="i in u.maxLevel" :key="i" class="pip" :class="{ on: i <= u.level }" />
              </span>
            </td>
            <td>
              <span v-if="!u.nextLevel" class="muted">{{ t('smithy.maxed') }}</span>
              <div v-else class="costs">
                <span v-for="r in RESOURCE_KEYS" :key="r" :class="{ short: current && u.nextCost && current[r] < u.nextCost[r] }">
                  <GameIcon :name="`resource.${r}`" :size="20" /> {{ $n(u.nextCost![r]) }}
                </span>
                <span>⏱ {{ formatDuration(u.nextSeconds ?? 0) }}</span>
              </div>
            </td>
            <td class="act">
              <template v-if="u.nextLevel">
                <small v-if="u.blockedBy === 'smithy_too_low'" class="muted">{{ t('smithy.needsSmithy', { level: u.smithyLevelNeeded }) }}</small>
                <button v-else type="button" class="small-btn" :disabled="!canOrder(u)" @click="research(u.unit)">
                  {{ u.nextLevel === 1 ? t('smithy.research') : t('smithy.upgrade', { level: u.nextLevel }) }}
                </button>
              </template>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </section>
</template>

<style scoped>
.smithy h2 { margin-bottom: .25rem; }
.active { display: flex; flex-wrap: wrap; align-items: center; gap: .6rem; padding: .6rem; margin: .5rem 0; border: 1px solid var(--line); border-radius: 6px; background: var(--panel); }
.progress { flex-basis: 100%; height: 6px; background: var(--panel-2); border-radius: 999px; overflow: hidden; }
.progress span { display: block; height: 100%; width: 100%; transform-origin: left; transition: transform 1s linear; border-radius: 999px; background: linear-gradient(90deg, #b83a20, #d9a441); }
.table { width: 100%; border-collapse: separate; border-spacing: 0; margin-top: .5rem; }
.table th, .table td { text-align: left; padding: .55rem .7rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.name { display: flex; align-items: center; gap: .4rem; font-weight: 600; }
.pips { display: inline-flex; gap: 3px; }
.pip { width: 12px; height: 12px; border-radius: 3px; border: 1px solid var(--line-strong); background: #fffdf7; }
.pip.on { background: var(--accent); border-color: var(--accent); }
.costs { display: flex; flex-wrap: wrap; gap: .2rem .6rem; }
.short { color: var(--danger); }
.act { text-align: right; white-space: nowrap; }
.small-btn { padding: .3rem .6rem; font-size: .85rem; }
</style>
