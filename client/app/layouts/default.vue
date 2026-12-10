<script setup lang="ts">
// Pages outside a village (login, worlds, shared reports): a slim title bar and the footer.
const { t } = useI18n()
</script>

<template>
  <div class="shell">
    <header class="title-bar">
      <NuxtLink to="/" class="brand">{{ t('app.title') }}</NuxtLink>
    </header>
    <main class="content">
      <slot />
    </main>
    <GameFooter />
  </div>
</template>
