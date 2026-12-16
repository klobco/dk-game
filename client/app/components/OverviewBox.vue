<script setup lang="ts">
// A box on the village overview: a gold-brown title bar with a button that folds the box away.
// Which boxes are folded is remembered on this device, per box.
const props = defineProps<{ id: string; title: string }>()
const { t } = useI18n()

const KEY = 'dk.overview.folded'
const folded = ref(false)

function read(): string[] {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '[]')
  } catch {
    return []
  }
}

onMounted(() => { folded.value = read().includes(props.id) })

function toggle() {
  folded.value = !folded.value
  const rest = read().filter(k => k !== props.id)
  localStorage.setItem(KEY, JSON.stringify(folded.value ? [...rest, props.id] : rest))
}
</script>

<template>
  <section class="ov-box" :class="{ folded }">
    <header class="ov-head">
      <h3><slot name="title">{{ title }}</slot></h3>
      <slot name="tools" />
      <button type="button" class="fold" :aria-expanded="!folded" :title="folded ? t('overview.expand') : t('overview.collapse')" @click="toggle">
        {{ folded ? '+' : '−' }}
      </button>
    </header>
    <div v-show="!folded" class="ov-body">
      <slot />
    </div>
  </section>
</template>

<style scoped>
.ov-box { background: var(--panel); border: 1px solid var(--line-strong); border-radius: var(--radius-sm); overflow: hidden; min-width: 0; }
.ov-head { display: flex; align-items: center; gap: .4rem; padding: .18rem .3rem .18rem .5rem; background: var(--head); border-bottom: 1px solid var(--line-strong); }
.folded .ov-head { border-bottom: 0; }
.ov-head h3 { flex: 1; min-width: 0; margin: 0; font-family: var(--body-font); font-size: .9rem; font-style: italic; font-weight: 700; color: var(--head-ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.fold {
  flex: none; width: 1.15rem; height: 1.15rem; padding: 0; display: grid; place-items: center; line-height: 1; font-size: .9rem;
  background: var(--panel); color: var(--ink); border: 1px solid var(--frame); border-radius: 2px; box-shadow: none; text-shadow: none;
}
.fold:hover:not(:disabled) { background: #fff; color: var(--accent); box-shadow: none; }
</style>
