<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { stableComputed } from '~/utils/stable'
import { unitsReady } from '~/utils/recruit'

// Village overview: the village picture (clickable buildings) with armies on the way below it,
// plus production, troops and the build queue beside it.
const { t } = useI18n()
const { village, serverNow } = useVillageState()

const { bonusText } = useBonuses(() => village.value?.worldId)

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

const queue = computed(() => village.value?.buildQueue ?? [])
</script>

<template>
  <div v-if="village" class="overview">
    <div class="main-col">
      <VillageScene />
      <TroopMovementsBox />
    </div>

    <aside class="panels">
      <section class="panel">
        <h3>{{ t('village.production') }}</h3>
        <p v-for="key in RESOURCE_KEYS" :key="key" class="row">
          <GameIcon :name="`resource.${key}`" :size="24" /> {{ t(`resources.${key}`) }}
          <strong>{{ t('village.perHour', { amount: Math.round(village.productionPerHour[key]) }) }}</strong>
        </p>
        <p v-if="village.bonus" class="bonus-line">★ {{ t('village.bonus') }}: {{ bonusText(village.bonus) }}</p>
      </section>

      <section class="panel">
        <h3>{{ t('village.troops') }}</h3>
        <p v-if="!troops.length" class="muted">{{ t('village.noTroops') }}</p>
        <p v-for="u in troops" :key="u.key" class="row">
          <GameIcon :name="`unit.${u.key}`" :size="24" /> {{ t(`units.${u.key}.name`) }} <strong>{{ u.count }}</strong>
        </p>
        <NuxtLink :to="`${base}/troops`">» {{ t('army.sendTroops') }}</NuxtLink>
      </section>

      <section class="panel">
        <h3>{{ t('village.queue') }}</h3>
        <p v-if="!queue.length" class="muted">{{ t('village.queueEmpty') }}</p>
        <p v-for="(o, i) in queue" :key="o.id" class="row queue-row">
          <GameIcon :name="`building.${o.building}`" :size="24" />
          <span>{{ t(`buildings.${o.building}.name`) }} <small class="muted">{{ t('village.level', { level: o.targetLevel }) }}</small></span>
          <strong v-if="i === 0"><Countdown :to="o.finishesAt" /></strong>
          <strong v-else class="muted">{{ t('village.inLine') }}</strong>
        </p>
        <NuxtLink :to="`${base}/building/keep`">» {{ t(`buildings.keep.name`) }}</NuxtLink>
      </section>

    </aside>
  </div>
</template>

<style scoped>
.bonus-line { margin: .4rem 0 0; color: #7a5200; font-weight: 700; }
.overview { display: grid; gap: 1rem; grid-template-columns: minmax(0, 1fr) 18rem; align-items: start; }
@media (max-width: 820px) { .overview { grid-template-columns: 1fr; } }
.main-col { display: grid; gap: .8rem; min-width: 0; }
.panels { display: grid; gap: .6rem; }
.panel { padding: 0 .85rem .6rem; }
.panel h3 { font-size: 1.02rem; margin: 0 -.85rem .45rem; padding: .5rem .85rem; background: var(--head); border-bottom: 1px solid var(--line); }
.panel p { margin: 0; padding: .32rem 0; }
.panel .row + .row, .panel .row + .bonus-line { border-top: 1px solid var(--line); }
.panel > a { display: inline-block; margin-top: .3rem; }
.row { display: flex; align-items: center; gap: .35rem; flex-wrap: wrap; }
.row strong { margin-left: auto; white-space: nowrap; font-variant-numeric: tabular-nums; }
</style>
