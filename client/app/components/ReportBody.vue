<script setup lang="ts">
import { RESOURCE_KEYS } from '~/utils/resources'
import { BATTLE_KINDS, type ReportView } from '~/utils/reports'

// The content of one report, shared by the report screen and (later) the public link page.
const props = defineProps<{ report: Pick<ReportView, 'kind' | 'happenedAt' | 'data'> & { hidden?: string[]; forwardedBy?: string | null } }>()
const { t, locale } = useI18n()
const displayName = useVillageName()

const d = computed(() => props.report.data)
const hidden = (part: string) => (props.report.hidden ?? []).includes(part)
const battle = computed(() => BATTLE_KINDS.includes(props.report.kind))
const support = computed(() => props.report.kind.startsWith('support_'))
const trade = computed(() => props.report.kind.startsWith('trade_'))
const diplomacy = computed(() => props.report.kind.startsWith('diplomacy_'))
const route = useRoute()
const when = computed(() => new Date(props.report.happenedAt).toLocaleString(locale.value, { dateStyle: 'medium', timeStyle: 'medium' }))
const lootTotal = computed(() => d.value.loot ? RESOURCE_KEYS.reduce((s, r) => s + (d.value.loot[r] ?? 0), 0) : 0)
const winner = computed(() => {
  const side = d.value.attackerWon ? d.value.attacker : d.value.defender
  return side.playerName ?? displayName(side.name)
})
</script>

<template>
  <article class="report-body">
    <p v-if="report.forwardedBy" class="forwarded">{{ t('reports.forwardedBy', { name: report.forwardedBy }) }}</p>
    <!-- Battle -->
    <template v-if="battle">
      <h1 class="headline">
        <i18n-t keypath="reports.headline.attack" tag="span">
          <template #attacker><PlayerLink :name="d.attacker.playerName" :id="d.attacker.playerId" /></template>
          <template #origin><VillageLink :name="d.attacker.name" :x="d.attacker.x" :y="d.attacker.y" /></template>
          <template #target><VillageLink :name="d.defender.name" :x="d.defender.x" :y="d.defender.y" /></template>
        </i18n-t>
      </h1>
      <p class="when">{{ when }}</p>
      <p class="outcome" :class="d.attackerWon ? 'won' : 'lost'">{{ t('reports.wins', { name: winner }) }}</p>

      <section class="side">
        <div class="side-head"><strong>{{ t('reports.attacker') }}:</strong> <PlayerLink :name="d.attacker.playerName" :id="d.attacker.playerId" /></div>
        <p class="place">{{ t('reports.origin') }}: <VillageLink :name="d.attacker.name" :x="d.attacker.x" :y="d.attacker.y" /></p>
        <p v-if="!d.attackerSent" class="muted hidden-part">{{ t('reports.hiddenPart') }}</p>
        <UnitGrid v-else :counts="d.attackerSent" :lost="d.attackerLost" :lost-hidden="hidden('attackerLosses')" :count-label="t('reports.count')" />
      </section>

      <section class="side">
        <div class="side-head"><strong>{{ t('reports.defender') }}:</strong> <PlayerLink :name="d.defender.playerName" :id="d.defender.playerId" /></div>
        <p class="place">{{ t('reports.target') }}: <VillageLink :name="d.defender.name" :x="d.defender.x" :y="d.defender.y" /></p>
        <p v-if="!d.defenderUnits && hidden('defenderUnits')" class="muted hidden-part">{{ t('reports.hiddenPart') }}</p>
        <p v-else-if="!d.defenderUnits" class="muted">{{ t('reports.noInformation') }}</p>
        <UnitGrid v-else :counts="d.defenderUnits" :lost="d.defenderLost" :lost-hidden="hidden('defenderLosses')" :count-label="t('reports.count')" />
        <p v-if="d.defenderUnits && d.rampartLevel" class="muted">{{ t('reports.rampart', { level: d.rampartLevel }) }}</p>
        <template v-if="d.conquest">
          <p v-if="d.conquest.conquered" class="alert">{{ t('reports.conquered', { village: `${displayName(d.defender.name)} ${t('village.coords', { x: d.defender.x, y: d.defender.y })}` }) }}</p>
          <p v-else class="alert">{{ t('reports.allegianceDropped', { before: d.conquest.allegianceBefore, after: d.conquest.allegianceAfter }) }}</p>
        </template>
        <template v-if="d.siege">
          <p v-if="d.siege.rampartInBattle !== d.rampartLevel" class="muted">{{ t('reports.siegeRampart', { level: d.siege.rampartInBattle }) }}</p>
          <p v-if="d.siege.rampartAfter < d.rampartLevel" class="alert">{{ t('reports.rampartDamaged', { before: d.rampartLevel, after: d.siege.rampartAfter }) }}</p>
          <template v-if="d.siege.target && d.attackerWon">
            <p v-if="d.siege.targetAfter < d.siege.targetBefore" class="alert">{{ t('reports.buildingDamaged', { building: t(`buildings.${d.siege.target}.name`), before: d.siege.targetBefore, after: d.siege.targetAfter }) }}</p>
            <p v-else class="muted">{{ t('reports.buildingHeld', { building: t(`buildings.${d.siege.target}.name`), level: d.siege.targetBefore }) }}</p>
          </template>
        </template>
      </section>

      <section v-if="d.attackerWon && hidden('loot')" class="side loot">
        <strong>{{ t('army.loot') }}:</strong> <span class="muted hidden-part">{{ t('reports.hiddenPart') }}</span>
      </section>
      <section v-else-if="d.attackerWon && d.loot" class="side loot">
        <strong>{{ t('army.loot') }}:</strong>
        <span v-for="key in RESOURCE_KEYS" :key="key"><GameIcon :name="`resource.${key}`" :size="24" :label="t(`resources.${key}`)" /> {{ d.loot[key] }}</span>
        <span class="total">{{ lootTotal }}/{{ d.carryCapacity }}</span>
      </section>
    </template>

    <!-- Support arrived -->
    <template v-else-if="support">
      <h1 class="headline">
        <i18n-t keypath="reports.headline.support" tag="span">
          <template #from><VillageLink :name="d.from.name" :x="d.from.x" :y="d.from.y" /></template>
          <template #to><VillageLink :name="d.to.name" :x="d.to.x" :y="d.to.y" /></template>
        </i18n-t>
      </h1>
      <p class="when">{{ when }}</p>
      <section class="side">
        <div class="side-head"><strong>{{ t('reports.sender') }}:</strong> <PlayerLink :name="d.from.playerName" :id="d.from.playerId" /></div>
        <p class="place">{{ t('reports.receiver') }}: <PlayerLink :name="d.to.playerName" :id="d.to.playerId" /></p>
        <p v-if="!d.units" class="muted hidden-part">{{ t('reports.hiddenPart') }}</p>
        <UnitGrid v-else :counts="d.units" :count-label="t('reports.count')" />
      </section>
    </template>

    <!-- Merchants delivered -->
    <template v-else-if="trade">
      <h1 class="headline">
        <i18n-t keypath="reports.headline.trade" tag="span">
          <template #from><VillageLink :name="d.from.name" :x="d.from.x" :y="d.from.y" /></template>
          <template #to><VillageLink :name="d.to.name" :x="d.to.x" :y="d.to.y" /></template>
        </i18n-t>
      </h1>
      <p class="when">{{ when }}</p>
      <section class="side">
        <div class="side-head"><strong>{{ t('reports.sender') }}:</strong> <PlayerLink :name="d.from.playerName" :id="d.from.playerId" /></div>
        <p class="place">{{ t('reports.receiver') }}: <PlayerLink :name="d.to.playerName" :id="d.to.playerId" /></p>
        <p v-if="!d.goods" class="loot"><strong>{{ t('army.goods') }}:</strong> <span class="muted hidden-part">{{ t('reports.hiddenPart') }}</span></p>
        <p v-else class="loot">
          <strong>{{ t('army.goods') }}:</strong>
          <span v-for="key in RESOURCE_KEYS" :key="key"><GameIcon :name="`resource.${key}`" :size="24" :label="t(`resources.${key}`)" /> {{ d.goods[key] }}</span>
        </p>
        <p v-if="d.lost && RESOURCE_KEYS.some(k => d.lost[k] > 0)" class="alert">
          {{ t('reports.tradeLost') }}
          <span v-for="key in RESOURCE_KEYS" v-show="d.lost[key] > 0" :key="key"><GameIcon :name="`resource.${key}`" :size="22" /> {{ d.lost[key] }}</span>
        </p>
      </section>
    </template>

    <!-- Diplomacy between tribes -->
    <template v-else-if="diplomacy">
      <h1 class="headline">{{ t(`reports.kind.${report.kind}`, { tribe: d.tribe.tag, relation: t(`tribe.relation.${d.relation}`) }) }}</h1>
      <p class="when">{{ when }}</p>
      <section class="side">
        <div class="side-head"><strong>{{ t('ranking.tribe') }}:</strong> <TribeLink :tag="`${d.tribe.name} [${d.tribe.tag}]`" :id="d.tribe.id" /></div>
        <p>{{ t(`reports.diplomacy.${report.kind}`, { tribe: d.tribe.tag, relation: t(`tribe.relation.${d.relation}`), name: d.by }) }}</p>
        <NuxtLink v-if="route.params.id && report.kind === 'diplomacy_requested'" :to="`/village/${route.params.id}/tribe/diplomacy`" class="button">{{ t('reports.diplomacy.answer') }}</NuxtLink>
      </section>
    </template>
  </article>
</template>

<style scoped>
.forwarded { font-style: italic; color: var(--muted); margin: 0 0 .4rem; }
.hidden-part { font-style: italic; }
.headline { font-size: 1.25rem; line-height: 1.35; margin: 0 0 .3rem; }
.when { color: var(--muted); font-weight: 600; margin: 0 0 .5rem; font-variant-numeric: tabular-nums; }
.outcome { display: inline-block; font-weight: 700; font-size: 1rem; margin: 0 0 .85rem; padding: .2rem .7rem; border-radius: 999px; }
.outcome.won { color: #2f5a28; background: #e3efd3; }
.outcome.lost { color: var(--danger); background: #f8e0d8; }
.side { border: 1px solid var(--line); border-radius: var(--radius-sm); padding: .6rem .8rem; margin-bottom: .75rem; background: var(--panel); box-shadow: var(--shadow-sm); }
.side-head { background: var(--head); margin: -.6rem -.8rem .5rem; padding: .5rem .8rem; border-bottom: 1px solid var(--line); }
.place { margin: .2rem 0 .4rem; }
.alert { font-weight: 600; color: var(--danger); }
.loot { display: flex; gap: .4rem 1rem; flex-wrap: wrap; align-items: center; }
.loot .total { margin-left: auto; }
</style>
