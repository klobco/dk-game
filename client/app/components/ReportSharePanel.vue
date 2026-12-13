<script setup lang="ts">
import { hideableParts, type ReportView } from '~/utils/reports'

// Share a report by public link or forward it to a player, optionally hiding parts first.
const props = defineProps<{ report: ReportView }>()
const { t } = useI18n()
const parts = computed(() => hideableParts(props.report.kind).filter(p => !(props.report.hidden ?? []).includes(p)))
const hide = reactive<Record<string, boolean>>({})
const link = ref<string | null>(null)
const copied = ref(false)
const playerName = ref('')
const forwarded = ref<string | null>(null)
const error = ref<unknown>(null)
const working = ref(false)

const chosen = () => parts.value.filter(p => hide[p])

async function share() {
  working.value = true
  error.value = null
  try {
    const res = await api<{ token: string }>(`/api/reports/${props.report.id}/share`, { method: 'POST', body: { hide: chosen() } })
    link.value = `${window.location.origin}/report/${res.token}`
    copied.value = false
  } catch (e) {
    error.value = e
  } finally {
    working.value = false
  }
}

async function copy() {
  if (!link.value) return
  try {
    await navigator.clipboard.writeText(link.value)
    copied.value = true
  } catch {
    copied.value = false
  }
}

async function forward() {
  working.value = true
  error.value = null
  forwarded.value = null
  try {
    await api(`/api/reports/${props.report.id}/forward`, { method: 'POST', body: { playerName: playerName.value, hide: chosen() } })
    forwarded.value = playerName.value
    playerName.value = ''
  } catch (e) {
    error.value = e
  } finally {
    working.value = false
  }
}
</script>

<template>
  <section class="share">
    <h2>{{ t('reports.share.title') }}</h2>
    <FormErrors :error="error" />
    <fieldset v-if="parts.length" class="hide">
      <legend>{{ t('reports.share.hide') }}</legend>
      <label v-for="p in parts" :key="p"><input v-model="hide[p]" type="checkbox"> {{ t(`reports.share.part.${p}`) }}</label>
    </fieldset>

    <div class="row">
      <button type="button" :disabled="working" @click="share">{{ t('reports.share.createLink') }}</button>
    </div>
    <div v-if="link" class="row link">
      <input :value="link" readonly :aria-label="t('reports.share.link')" @focus="($event.target as HTMLInputElement).select()">
      <button type="button" class="secondary" @click="copy">{{ copied ? t('reports.share.copied') : t('reports.share.copy') }}</button>
    </div>

    <form class="row" @submit.prevent="forward">
      <NameSuggest v-model="playerName" kind="player" required :placeholder="t('reports.share.playerName')" :aria-label="t('reports.share.playerName')" />
      <button type="submit" :disabled="working || !playerName.trim()">{{ t('reports.share.forward') }}</button>
    </form>
    <p v-if="forwarded" class="ok">{{ t('reports.share.forwarded', { name: forwarded }) }}</p>
  </section>
</template>

<style scoped>
.share { border-top: 1px solid var(--line); margin-top: 1rem; padding-top: .5rem; }
.share h2 { font-size: 1.05rem; }
.hide { border: 1px solid var(--line); border-radius: 6px; display: flex; flex-wrap: wrap; gap: .3rem 1rem; padding: .4rem .6rem; }
.hide label { display: flex; align-items: center; gap: .3rem; }
.row { display: flex; gap: .5rem; align-items: center; margin-top: .5rem; flex-wrap: wrap; }
.row input[type=text], .link input { flex: 1; min-width: 12rem; }
.ok { color: #3f6a3a; font-weight: 600; }
</style>
