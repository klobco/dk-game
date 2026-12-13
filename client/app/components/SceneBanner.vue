<script setup lang="ts">
// A small picture of a village for pages outside the game (login, register, worlds), drawn from the skin's scene art.
const props = withDefaults(defineProps<{ buildings?: string[] }>(), { buildings: () => ['storehouse', 'keep', 'barracks'] })
const { icon } = useSkin()
</script>

<template>
  <div class="scene-banner" aria-hidden="true">
    <img v-for="(b, i) in props.buildings" :key="b" :src="icon(`scene.${b}`)" alt="" :class="`b${i}`">
  </div>
</template>

<style scoped>
.scene-banner {
  position: relative; height: 7.5rem; margin: -1.25rem -1.25rem 1rem; border-radius: var(--radius) var(--radius) 0 0; overflow: hidden;
  background:
    radial-gradient(ellipse 60% 40% at 50% 100%, #d7bf8c 0 55%, transparent 56%),
    radial-gradient(ellipse at 50% 20%, #b3cf7c, #7fa451 75%);
  border-bottom: 1px solid rgba(107, 68, 34, .3);
  box-shadow: inset 0 -12px 24px rgba(30, 40, 10, .18);
}
.scene-banner img { position: absolute; bottom: -.4rem; width: 9.5rem; filter: drop-shadow(0 4px 6px rgba(0, 0, 0, .2)); }
.b0 { left: 4%; width: 7.5rem !important; bottom: -.2rem !important; }
.b1 { left: 50%; transform: translateX(-50%); width: 10.5rem !important; z-index: 1; }
.b2 { right: 4%; width: 7.5rem !important; bottom: -.2rem !important; }
@media (max-width: 700px) {
  .scene-banner { margin: -.85rem -.7rem .9rem; border-radius: 12px 12px 0 0; }
}
</style>
