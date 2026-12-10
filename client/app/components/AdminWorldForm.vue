<script setup lang="ts">
import { MULTIPLIERS, fromLocalInput, toLocalInput, type WorldSettings } from '~/utils/admin'

// Every world setting in one form. Map size and balance version can't change once the world has villages.
const props = defineProps<{ versions: string[]; populated?: boolean; saving?: boolean }>()
const model = defineModel<WorldSettings>({ required: true })
const emit = defineEmits<{ submit: [] }>()
const { t } = useI18n()

const starts = computed({
  get: () => toLocalInput(model.value.startsAt),
  set: v => { model.value.startsAt = fromLocalInput(v) ?? model.value.startsAt },
})
const ends = computed({
  get: () => toLocalInput(model.value.endsAt),
  set: v => { model.value.endsAt = fromLocalInput(v) },
})
</script>

<template>
  <form class="world-form" @submit.prevent="emit('submit')">
    <fieldset>
      <legend class="bar-head">{{ t('admin.world.basics') }}</legend>
      <label>{{ t('admin.world.name') }}
        <input v-model="model.name" type="text" minlength="3" maxlength="60" required>
      </label>
      <label class="check"><input v-model="model.openForJoin" type="checkbox"> {{ t('admin.world.openForJoin') }}</label>
      <div class="row">
        <label>{{ t('admin.world.startsAt') }}<input v-model="starts" type="datetime-local" required></label>
        <label>{{ t('admin.world.endsAt') }}<input v-model="ends" type="datetime-local"></label>
      </div>
      <div class="row">
        <label>{{ t('admin.world.mapSize') }}
          <input v-model.number="model.mapSize" type="number" min="100" max="2000" required>
          <small class="muted">{{ populated ? t('admin.world.mapSizeLocked') : t('admin.world.mapSizeHint') }}</small>
        </label>
        <label>{{ t('admin.world.configVersion') }}
          <select v-model="model.configVersion" :disabled="populated">
            <option v-for="v in props.versions" :key="v" :value="v">{{ v }}</option>
          </select>
        </label>
        <label>{{ t('admin.world.protection') }}
          <input v-model.number="model.beginnerProtectionHours" type="number" min="0" max="720" required>
        </label>
      </div>
    </fieldset>

    <fieldset>
      <legend class="bar-head">{{ t('admin.world.multipliers') }}</legend>
      <p class="muted hint">{{ t('admin.world.multipliersHint') }}</p>
      <div class="grid-3">
        <label v-for="key in MULTIPLIERS" :key="key">{{ t(`admin.world.m.${key}`) }}
          <input v-model.number="model[key]" type="number" min="0.05" max="100" step="0.05" required>
          <small class="muted">{{ t(`admin.world.mHint.${key}`) }}</small>
        </label>
      </div>
    </fieldset>

    <slot />

    <button type="submit" :disabled="saving">{{ t('admin.save') }}</button>
  </form>
</template>

<style scoped>
.world-form { display: grid; gap: 1rem; }
fieldset { border: 1px solid var(--frame); border-radius: 4px; padding: 0 .8rem .8rem; display: grid; gap: .6rem; background: var(--panel); }
legend { width: calc(100% + 1.6rem); margin: 0 -.8rem; padding: .3rem .8rem; font-weight: 700; font-family: Georgia, serif; font-style: italic; }
.row { display: flex; flex-wrap: wrap; gap: .8rem; }
.row label { flex: 1 1 12rem; }
.grid-3 { display: grid; gap: .8rem; grid-template-columns: repeat(auto-fill, minmax(14rem, 1fr)); }
.check { display: flex; align-items: center; gap: .4rem; }
.hint { margin: .3rem 0 0; font-size: .9rem; }
small { font-weight: 400; }
button[type=submit] { justify-self: start; }
</style>
