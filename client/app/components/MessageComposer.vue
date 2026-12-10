<script setup lang="ts">
// A message text box with tag buttons above it (they wrap the selected text) and a preview.
import { TOOLBAR_TAGS, wrapSelection } from '~/utils/bbcode'

const props = defineProps<{ worldId: number; placeholder?: string; rows?: number }>()
const text = defineModel<string>({ required: true })
const { t } = useI18n()
const box = ref<HTMLTextAreaElement | null>(null)
const preview = ref(false)
const { tags, resolve } = useTagResolver(() => props.worldId)

const LABELS: Record<string, string> = { b: 'B', i: 'I', u: 'U', s: 'S', quote: '❝', coord: '⌖', player: '👤', tribe: '🛡', report: '📜' }

function wrap(tag: string) {
  preview.value = false
  const el = box.value
  const start = el?.selectionStart ?? text.value.length
  const end = el?.selectionEnd ?? text.value.length
  const next = wrapSelection(text.value, start, end, tag)
  text.value = next.text
  nextTick(() => {
    el?.focus()
    el?.setSelectionRange(next.cursor, next.cursor)
  })
}

async function showPreview() {
  preview.value = !preview.value
  if (preview.value) await resolve([text.value])
}

/** Adds text at the end (used for quotes) and focuses the box. */
function append(s: string) {
  preview.value = false
  text.value = text.value ? `${text.value.replace(/\n*$/, '\n')}${s}` : s
  nextTick(() => {
    box.value?.focus()
    box.value?.setSelectionRange(text.value.length, text.value.length)
  })
}

defineExpose({ append })
</script>

<template>
  <div class="composer">
    <div class="toolbar" role="toolbar" :aria-label="t('messages.toolbarLabel')">
      <button v-for="tag in TOOLBAR_TAGS" :key="tag" type="button" class="tool" :class="`tool-${tag}`"
        :title="t(`messages.tool.${tag}`)" :aria-label="t(`messages.tool.${tag}`)" @click="wrap(tag)">{{ LABELS[tag] }}</button>
      <button type="button" class="tool preview" :class="{ active: preview }" @click="showPreview">
        {{ preview ? t('messages.edit') : t('messages.preview') }}
      </button>
    </div>
    <div v-if="preview" class="preview-box"><MessageBody :body="text" :tags="tags" /></div>
    <textarea v-else ref="box" v-model="text" :rows="rows ?? 6" :placeholder="placeholder" maxlength="10000" />
  </div>
</template>

<style scoped>
.composer { display: grid; gap: 0; }
.toolbar { display: flex; flex-wrap: wrap; gap: .2rem; padding: .25rem; background: var(--panel); border: 1px solid var(--line); border-bottom: none; border-radius: 6px 6px 0 0; }
.tool { min-width: 2.1rem; height: 2.1rem; padding: 0 .45rem; background: #fffaf0; color: var(--ink); border: 1px solid var(--line); border-radius: 4px; font-size: .95rem; line-height: 1; }
.tool { text-shadow: none; box-shadow: none; font-weight: 600; }
.tool:hover:not(:disabled) { background: #f3e4c1; }
.tool-b { font-weight: 800; }
.tool-i { font-style: italic; }
.tool-u { text-decoration: underline; }
.tool-s { text-decoration: line-through; }
.tool.preview { margin-left: auto; font-size: .85rem; }
.tool.active { background: var(--line); }
textarea, .preview-box { width: 100%; box-sizing: border-box; border: 1px solid var(--line); border-radius: 0 0 6px 6px; padding: .5rem; font: inherit; background: #fffaf0; }
.preview-box { min-height: 6rem; }
textarea { resize: vertical; }
</style>
