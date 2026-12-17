<script setup lang="ts">
import type { VillageView } from '~/utils/village'

// Renaming the village, at the bottom of the Keep screen. Names need not be unique: the coordinates
// tell villages apart, so the name is always shown with them. The server trims and checks the name.
const MAX_LENGTH = 32
const { t } = useI18n()
const { village, show } = useVillageState()
const name = ref(village.value?.name ?? '')
const busy = ref(false)
const error = ref<unknown>(null)
const saved = ref(false)

watch(() => village.value?.id, () => { name.value = village.value?.name ?? ''; error.value = null; saved.value = false })

const unchanged = computed(() => name.value.trim().replace(/\s+/g, ' ') === village.value?.name)

async function save() {
  if (!village.value || busy.value) return
  busy.value = true
  error.value = null
  saved.value = false
  try {
    show(await api<VillageView>(`/api/villages/${village.value.id}/name`, { method: 'PUT', body: { name: name.value } }))
    name.value = village.value.name
    saved.value = true
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <section v-if="village" class="rename panel">
    <h2 class="bar-head">{{ t('village.rename.title') }}</h2>
    <form class="rename-form" @submit.prevent="save">
      <label class="field">
        <span class="sr-only">{{ t('village.rename.label') }}</span>
        <input v-model="name" type="text" :maxlength="MAX_LENGTH" required autocomplete="off"
               :aria-label="t('village.rename.label')" @input="saved = false">
      </label>
      <button type="submit" :disabled="busy || unchanged || !name.trim()">{{ t('village.rename.save') }}</button>
    </form>
    <FormErrors :error="error" />
    <p v-if="saved" class="ok">✔ {{ t('village.rename.saved') }}</p>
    <p class="muted hint">{{ t('village.rename.hint', { max: MAX_LENGTH, coords: t('village.coords', { x: village.x, y: village.y }) }) }}</p>
  </section>
</template>

<style scoped>
.rename { margin-top: 1.25rem; padding: 0 0 .6rem; overflow: hidden; }
.rename .bar-head { margin: 0; padding: .4rem .6rem; }
.rename-form { display: flex; gap: .5rem; flex-wrap: wrap; padding: .6rem .6rem 0; }
.field { flex: 1; min-width: 12rem; max-width: 24rem; display: flex; }
.field input { width: 100%; }
.ok { margin: .4rem .6rem 0; color: var(--good); font-weight: 600; }
.hint { margin: .4rem .6rem 0; font-size: .85rem; }
.rename :deep(.error) { margin: .4rem .6rem 0; }
</style>
