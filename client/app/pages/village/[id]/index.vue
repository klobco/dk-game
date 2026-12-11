<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import { unitsReady } from '~/utils/recruit'

// Village overview: a picture of the village with every building, plus production, troops and what is under way.
const { t } = useI18n()
const { village, now, offset, serverNow } = useVillageState()

// Where each building stands in the picture, in percent of width and height.
const SPOTS: Record<string, { x: number; y: number }> = {
  keep: { x: 50, y: 36 },
  barracks: { x: 27, y: 58 },
  stables: { x: 73, y: 60 },
  smithy: { x: 50, y: 62 },
  workshop: { x: 14, y: 50 },
  market: { x: 84, y: 46 },
  manor: { x: 30, y: 82 },
  rampart: { x: 50, y: 86 },
  sawmill: { x: 12, y: 20 },
  quarry: { x: 88, y: 18 },
  mine: { x: 88, y: 82 },
  storehouse: { x: 31, y: 18 },
  granary: { x: 69, y: 18 },
}

const { bonusText } = useBonuses(() => village.value?.worldId)

const base = computed(() => `/village/${village.value?.id}`)

const troops = computed(() => (village.value?.units ?? [])
  .map(u => ({
    key: u.key,
    count: u.home + (village.value?.recruitQueue ?? [])
      .filter(o => o.unit === u.key)
      .reduce((s, o) => s + unitsReady(o, serverNow.value) - o.done, 0),
  }))
  .filter(u => u.count > 0))

const nextBuild = computed(() => village.value?.buildQueue[0] ?? null)
const movementCount = computed(() => village.value?.movements.length ?? 0)
</script>

<template>
  <div v-if="village" class="overview">
    <div class="scene" role="img" :aria-label="village.name">
      <div class="plaza" />
      <div v-if="village.buildings.find(b => b.key === 'rampart')?.level" class="wall" />
      <NuxtLink
        v-for="b in village.buildings"
        :key="b.key"
        :to="`${base}/building/${b.key}`"
        class="spot"
        :class="{ unbuilt: b.level === 0, upgrading: b.queuedLevel > b.level }"
        :style="{ left: `${SPOTS[b.key]?.x ?? 50}%`, top: `${SPOTS[b.key]?.y ?? 50}%` }"
        :title="`${t(`buildings.${b.key}.name`)} · ${b.level > 0 ? t('village.level', { level: b.level }) : t('village.notBuilt')}`"
      >
        <GameIcon :name="`building.${b.key}`" :size="52" :label="t(`buildings.${b.key}.name`)" />
        <span class="badge">{{ b.level > 0 ? b.level : '+' }}</span>
        <span class="label">{{ t(`buildings.${b.key}.name`) }}</span>
      </NuxtLink>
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
        <p v-if="!nextBuild" class="muted">{{ t('village.queueEmpty') }}</p>
        <p v-else class="row">
          <GameIcon :name="`building.${nextBuild.building}`" :size="24" />
          {{ t(`buildings.${nextBuild.building}.name`) }} {{ nextBuild.targetLevel }}
          <strong>{{ formatDuration(secondsUntil(nextBuild.finishesAt, now, offset)) }}</strong>
        </p>
        <NuxtLink :to="`${base}/building/keep`">» {{ t(`buildings.keep.name`) }}</NuxtLink>
      </section>

      <section v-if="movementCount" class="panel">
        <h3>{{ t('army.movements') }}</h3>
        <p class="row">{{ t('game.movementsUnderWay', { n: movementCount }) }}</p>
        <NuxtLink :to="`${base}/troops`">» {{ t('game.show') }}</NuxtLink>
      </section>
    </aside>
  </div>
</template>

<style scoped>
.bonus-line { margin: .4rem 0 0; color: #7a5200; font-weight: 700; }
.overview { display: grid; gap: 1rem; grid-template-columns: minmax(0, 1fr) 18rem; align-items: start; }
@media (max-width: 820px) { .overview { grid-template-columns: 1fr; } }
.scene {
  position: relative; aspect-ratio: 16 / 11; border-radius: 10px; overflow: hidden; border: 2px solid var(--line);
  background:
    radial-gradient(circle at 20% 80%, #7fa35a 0 8%, transparent 9%),
    radial-gradient(circle at 85% 45%, #7fa35a 0 6%, transparent 7%),
    linear-gradient(160deg, #9dbb6e, #84a85a);
}
.plaza {
  position: absolute; left: 50%; top: 52%; width: 46%; height: 42%; transform: translate(-50%, -50%);
  background: radial-gradient(ellipse at center, #e3cf9e 0 55%, #d4bd86 56% 100%); border-radius: 50%;
  box-shadow: 0 0 0 .6rem rgba(227, 207, 158, .35);
}
.wall { position: absolute; inset: 5%; border: .35rem dashed #8c7b62; border-radius: 45%; opacity: .7; pointer-events: none; }
.spot {
  position: absolute; transform: translate(-50%, -50%); display: grid; justify-items: center; gap: .1rem;
  text-decoration: none; color: var(--ink);
}
.spot img { filter: drop-shadow(0 3px 2px rgba(0, 0, 0, .3)); transition: transform .15s; }
.spot:hover img, .spot:focus-visible img { transform: scale(1.1); }
.spot.unbuilt img { opacity: .35; filter: grayscale(1); }
.badge {
  position: absolute; top: -.2rem; right: -.4rem; min-width: 1.4rem; padding: 0 .3rem; border-radius: 1rem;
  background: #3f6a3a; color: #fff; font-size: .8rem; font-weight: 700; text-align: center; border: 2px solid #fff;
}
.spot.unbuilt .badge { background: #8c7b62; }
.spot.upgrading .badge { background: var(--accent); }
.label {
  font-size: .72rem; font-weight: 600; background: rgba(255, 250, 240, .85); padding: 0 .3rem; border-radius: 4px;
  white-space: nowrap;
}
@media (max-width: 520px) {
  .spot img { width: 36px; height: 36px; }
  .label { display: none; }
}
.panels { display: grid; gap: .6rem; }
.panel { border: 1px solid var(--frame); border-radius: 4px; padding: 0 .7rem .5rem; background: var(--panel); box-shadow: 0 1px 3px rgba(0, 0, 0, .25); overflow: hidden; }
.panel h3 { font-size: 1rem; margin: 0 -.7rem .35rem; padding: .25rem .7rem; background: linear-gradient(#e3cb98, #d4b57a); border-bottom: 1px solid var(--frame); }
.panel p { margin: .2rem 0; }
.row { display: flex; align-items: center; gap: .35rem; flex-wrap: wrap; }
.row strong { margin-left: auto; white-space: nowrap; font-variant-numeric: tabular-nums; }
</style>
