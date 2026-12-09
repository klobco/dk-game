<script setup lang="ts">
const { me, logout } = useAuth()
const { t } = useI18n()
</script>

<template>
  <div class="shell">
    <header class="topbar">
      <NuxtLink to="/" class="brand">{{ t('app.title') }}</NuxtLink>
      <nav class="nav">
        <NuxtLink v-if="me" to="/worlds">{{ t('nav.worlds') }}</NuxtLink>
        <LanguageSwitcher />
        <button v-if="me" class="link" type="button" @click="logout">{{ t('nav.logout') }}</button>
      </nav>
    </header>
    <main class="content">
      <slot />
    </main>
  </div>
</template>
