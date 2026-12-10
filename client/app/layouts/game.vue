<script setup lang="ts">
// Inside a village: the shell page draws its own full-width top bar, so this layout only adds the footer.
</script>

<template>
  <div class="shell game-shell">
    <slot />
    <GameFooter />
  </div>
</template>
