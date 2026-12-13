<script setup lang="ts">
// Shows the question asked through useConfirm() as a modal dialog in the game's style.
const { t } = useI18n()
const pending = useConfirmState()
const dialog = ref<HTMLDialogElement | null>(null)

watch(pending, async (p) => {
  await nextTick()
  if (p && dialog.value && !dialog.value.open) dialog.value.showModal()
})

function answer(yes: boolean) {
  const p = pending.value
  pending.value = null
  dialog.value?.close()
  p?.resolve(yes)
}

function backdrop(e: MouseEvent) {
  if (e.target === dialog.value) answer(false)
}
</script>

<template>
  <dialog v-if="pending" ref="dialog" class="game-dialog confirm-dialog" @cancel.prevent="answer(false)" @click="backdrop">
    <div class="dialog-body">
      <p class="question">{{ pending.text }}</p>
    </div>
    <footer class="dialog-actions">
      <button type="button" class="secondary" @click="answer(false)">{{ t('dialog.cancel') }}</button>
      <button type="button" :class="{ danger: pending.danger }" autofocus @click="answer(true)">{{ pending.ok ?? t('dialog.confirm') }}</button>
    </footer>
  </dialog>
</template>

<style scoped>
.confirm-dialog { width: min(24rem, calc(100vw - 1.5rem)); }
.question { margin: 0; font-size: 1.05rem; line-height: 1.45; }
</style>
