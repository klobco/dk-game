<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { unitsReady } from '~/utils/recruit'
import { stableComputed } from '~/utils/stable'

// Village overview, laid out like the classic games: the village picture with armies on the way below it on the
// left; production, units, active effects, tribe and notes in narrow boxes on the right. Every box folds away.
const { t, locale } = useI18n()
const { village, offset, serverNow } = useVillageState()

const { bonusText } = useBonuses(() => village.value?.worldId)
const { home, load: loadTribe } = useTribe()
onMounted(() => { if (!home.value) loadTribe() })
const tribe = computed(() => home.value?.tribe ?? null)

const base = computed(() => `/village/${village.value?.id}`)

// Units finished in a recruit batch count at once; stable so the overview doesn't re-render every second.
const troops = stableComputed(() => (village.value?.units ?? [])
  .map(u => ({
    key: u.key,
    count: u.home + (village.value?.recruitQueue ?? [])
      .filter(o => o.unit === u.key)
      .reduce((s, o) => s + unitsReady(o, serverNow.value) - o.done, 0),
  }))
  .filter(u => u.count > 0))

// "recruit" opens the barracks once there is one, otherwise the Keep, where it is built.
const recruitTo = computed(() => {
  const built = village.value?.buildings.some(b => b.key === 'barracks' && b.level > 0)
  return `${base.value}/building/${built ? 'barracks' : 'keep'}`
})

const hasEffects = computed(() => {
  const v = village.value
  return !!v && (!!v.bonus || !!v.protectedUntil || v.allegiance < 100)
})

function protectionEnd(iso: string) {
  return new Date(Date.parse(iso) - offset.value).toLocaleString(locale.value, { dateStyle: 'short', timeStyle: 'short' })
}
</script>

<template>
  <div v-if="village" class="overview">
    <div class="main-col">
      <VillageScene />
      <TroopMovementsBox />
    </div>

    <aside class="side-col">
      <OverviewBox id="production" :title="t('village.production')">
        <table class="rows">
          <tbody>
            <tr v-for="key in RESOURCE_KEYS" :key="key">
              <td class="ico"><GameIcon :name="`resource.${key}`" :size="18" /></td>
              <td>{{ t(`resources.${key}`) }}</td>
              <td class="num">{{ t('village.perHour', { amount: $n(Math.round(village.productionPerHour[key])) }) }}</td>
            </tr>
          </tbody>
        </table>
      </OverviewBox>

      <OverviewBox id="units" :title="t('overview.units')">
        <table class="rows">
          <tbody>
            <tr v-for="u in troops" :key="u.key">
              <td class="ico"><GameIcon :name="`unit.${u.key}`" :size="18" /></td>
              <td><strong>{{ $n(u.count) }}</strong> {{ t(`units.${u.key}.name`) }}</td>
            </tr>
            <tr v-if="!troops.length"><td class="muted empty" colspan="2">{{ t('overview.noUnits') }}</td></tr>
          </tbody>
        </table>
        <NuxtLink :to="recruitTo" class="more">» {{ t('overview.recruit') }}</NuxtLink>
      </OverviewBox>

      <OverviewBox id="effects" :title="t('overview.effects')">
        <table class="rows">
          <tbody>
            <tr v-if="village.bonus"><td class="ico">★</td><td class="bonus-line">{{ bonusText(village.bonus) }}</td></tr>
            <tr v-if="village.protectedUntil"><td class="ico">🛡</td><td>{{ t('village.protectedUntil', { date: protectionEnd(village.protectedUntil) }) }}</td></tr>
            <tr v-if="village.allegiance < 100"><td class="ico">⚑</td><td class="warn">{{ t('overview.allegiance', { n: Math.floor(village.allegiance) }) }}</td></tr>
            <tr v-if="!hasEffects"><td class="muted empty" colspan="2">{{ t('overview.noEffects') }}</td></tr>
          </tbody>
        </table>
      </OverviewBox>

      <OverviewBox id="tribe" :title="t('overview.tribe')">
        <p class="line">
          <template v-if="tribe">
            <TribeLink :tag="tribe.tag" :id="tribe.id" /> {{ tribe.name }}
          </template>
          <span v-else class="muted">{{ t('overview.noTribe') }}</span>
        </p>
      </OverviewBox>

      <VillageNotesBox :village-id="village.id" />
    </aside>
  </div>
</template>

<style scoped>
/* Two columns like the classic overview: a wide one with the village, a narrow one with the boxes. */
.overview { display: grid; gap: .6rem; grid-template-columns: minmax(0, 1fr) 15.5rem; align-items: start; }
@media (max-width: 820px) { .overview { grid-template-columns: 1fr; } }
.main-col, .side-col { display: grid; gap: .5rem; min-width: 0; }
.rows { width: 100%; border-collapse: collapse; font-size: .88rem; }
.rows td { padding: .2rem .35rem; border-bottom: 1px solid var(--line); vertical-align: middle; }
.rows tr:last-child td { border-bottom: 0; }
.rows .ico { width: 1.5rem; text-align: center; padding-right: 0; }
.rows .num { text-align: right; white-space: nowrap; font-variant-numeric: tabular-nums; }
.rows .empty { font-style: italic; }
.more { display: block; padding: .15rem .45rem .25rem; border-top: 1px solid var(--line); font-weight: 700; text-decoration: none; font-size: .88rem; }
.line { margin: 0; padding: .25rem .5rem; font-size: .88rem; }
.bonus-line { color: #7a5200; font-weight: 700; }
.warn { color: var(--danger); font-weight: 700; }
</style>
