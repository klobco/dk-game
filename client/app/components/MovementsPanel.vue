<script setup lang="ts">
import { formatDuration } from '~/utils/format'
import { secondsUntil } from '~/utils/time'
import type { MovementView, StationView, VillageRef } from '~/utils/army'

const props = defineProps<{
  movements: MovementView[]
  stationedHere: StationView[]
  stationedAway: StationView[]
  now: number
  offset: number
  busy: boolean
}>()
const emit = defineEmits<{ sendHome: [station: StationView] }>()
const { t } = useI18n()
const { label, villageName } = useMovementText()

function remaining(m: MovementView) {
  return secondsUntil(m.arrivesAt, props.now, props.offset)
}

function other(m: MovementView): VillageRef {
  return m.direction === 'outgoing' ? m.to : m.from
}

function unitList(units: Record<string, number> | null) {
  if (!units) return []
  return Object.entries(units).filter(([, c]) => c > 0)
}
</script>

<template>
  <section class="card movements">
    <h2>{{ t('army.movements') }}</h2>
    <p v-if="!movements.length" class="muted">{{ t('army.noMovements') }}</p>
    <ol v-else>
      <li v-for="m in movements" :key="m.id" class="movement" :class="[m.direction, m.kind]">
        <div class="movement-head">
          <span class="badge">{{ t(`army.kind.${m.kind === 'trade_return' || m.kind === 'trade' ? 'trade' : m.direction === 'returning' ? 'return' : m.kind}`) }}</span>
          <span>{{ label(m) }}</span>
        </div>
        <div class="movement-body">
          <strong>{{ formatDuration(remaining(m)) }}</strong>
          <span v-for="[key, count] in unitList(m.units)" :key="key" class="unit-chip">
            <GameIcon :name="`unit.${key}`" :size="24" :label="t(`units.${key}.name`)" /> {{ count }}
          </span>
          <span v-if="m.direction === 'incoming' && !m.units && m.kind !== 'trade'" class="muted">{{ t('army.unknownUnits') }}</span>
          <span v-if="m.loot" class="muted">
            {{ m.kind === 'trade' ? t('army.goods') : t('army.loot') }}:
            <GameIcon name="resource.timber" :size="22" /> {{ m.loot.timber }}
            <GameIcon name="resource.stone" :size="22" /> {{ m.loot.stone }}
            <GameIcon name="resource.ore" :size="22" /> {{ m.loot.ore }}
          </span>
        </div>
        <small v-if="other(m).playerName" class="muted">{{ t('army.player', { name: other(m).playerName }) }}</small>
      </li>
    </ol>
  </section>

  <section v-if="stationedHere.length || stationedAway.length" class="card stations">
    <template v-if="stationedHere.length">
      <h2>{{ t('army.supportHere') }}</h2>
      <ul>
        <li v-for="st in stationedHere" :key="st.id" class="station">
          <span>{{ villageName(st.village) }}<template v-if="st.village.playerName"> · {{ st.village.playerName }}</template></span>
          <span v-for="[key, count] in unitList(st.units)" :key="key" class="unit-chip">
            <GameIcon :name="`unit.${key}`" :size="24" :label="t(`units.${key}.name`)" /> {{ count }}
          </span>
          <button type="button" class="secondary" :disabled="busy" @click="emit('sendHome', st)">{{ t('army.sendBack') }}</button>
        </li>
      </ul>
    </template>
    <template v-if="stationedAway.length">
      <h2>{{ t('army.supportAway') }}</h2>
      <ul>
        <li v-for="st in stationedAway" :key="st.id" class="station">
          <span>{{ villageName(st.village) }}<template v-if="st.village.playerName"> · {{ st.village.playerName }}</template></span>
          <span v-for="[key, count] in unitList(st.units)" :key="key" class="unit-chip">
            <GameIcon :name="`unit.${key}`" :size="24" :label="t(`units.${key}.name`)" /> {{ count }}
          </span>
          <button type="button" class="secondary" :disabled="busy" @click="emit('sendHome', st)">{{ t('army.callBack') }}</button>
        </li>
      </ul>
    </template>
  </section>
</template>

<style scoped>
.movements ol, .stations ul { list-style: none; padding: 0; margin: 0; display: grid; gap: .6rem; }
.movement { border-left: 4px solid var(--line); padding: .5rem .7rem; display: grid; gap: .25rem; background: #fffdf7; border-radius: 8px; box-shadow: var(--shadow-sm); }
.movement.incoming.attack { border-color: var(--danger); }
.movement.outgoing.attack { border-color: var(--accent); }
.movement.support { border-color: #3f6a3a; }
.movement.returning { border-color: #3f5f8a; }
.movement.trade, .movement.trade_return { border-color: #b08a3a; }
.movement-head, .movement-body, .station { display: flex; flex-wrap: wrap; gap: .5rem; align-items: center; }
.badge { font-size: .75rem; font-weight: 700; padding: .1rem .5rem; border-radius: 999px; background: var(--panel-2); color: #4a2c14; }
.incoming.attack .badge { background: var(--danger); color: #fff; }
.unit-chip { display: inline-flex; align-items: center; gap: .2rem; }
</style>
