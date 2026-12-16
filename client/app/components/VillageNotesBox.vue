<script setup lang="ts">
// The player's own notes on this village, kept on the server so they follow the player to every device.
const props = defineProps<{ villageId: number }>()
const { t } = useI18n()

const body = ref('')
const draft = ref('')
const editing = ref(false)
const busy = ref(false)
const error = ref<unknown>(null)

async function load() {
  try {
    body.value = (await api<{ body: string }>(`/api/villages/${props.villageId}/notes`)).body
  } catch (e) {
    error.value = e
  }
}
onMounted(load)

function edit() {
  draft.value = body.value
  error.value = null
  editing.value = true
}

async function save() {
  busy.value = true
  error.value = null
  try {
    body.value = (await api<{ body: string }>(`/api/villages/${props.villageId}/notes`, { method: 'PUT', body: { body: draft.value } })).body
    editing.value = false
  } catch (e) {
    error.value = e
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <OverviewBox id="notes" :title="t('overview.notes')">
    <div class="notes">
      <FormErrors :error="error" />
      <template v-if="editing">
        <textarea v-model="draft" rows="6" maxlength="5000" :placeholder="t('overview.notesPlaceholder')" />
        <div class="actions">
          <button type="button" :disabled="busy" @click="save">{{ t('overview.save') }}</button>
          <button type="button" class="secondary" :disabled="busy" @click="editing = false">{{ t('overview.cancel') }}</button>
        </div>
      </template>
      <template v-else>
        <p v-if="body" class="text">{{ body }}</p>
        <button type="button" class="link more" @click="edit">» {{ t('overview.editNotes') }}</button>
      </template>
    </div>
  </OverviewBox>
</template>

<style scoped>
.notes { padding: .25rem .5rem .35rem; display: grid; gap: .3rem; }
.text { margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; font-size: .88rem; }
textarea { width: 100%; resize: vertical; font-size: .88rem; }
.actions { display: flex; gap: .4rem; }
.more { justify-self: start; font-weight: 700; text-decoration: none; }
</style>
