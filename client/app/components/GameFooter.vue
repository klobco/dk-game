<script setup lang="ts">
// The small bottom bar: worlds, logout and, where the domain does not fix it, the language.
const { me, logout } = useAuth()
const { t } = useI18n()
const domainLocale = useDomainLocale()
</script>

<template>
  <footer class="game-footer">
    <span class="brand-small">{{ t('app.title') }}</span>
    <NuxtLink v-if="me" to="/worlds">{{ t('nav.worlds') }}</NuxtLink>
    <NuxtLink v-if="me?.admin" to="/admin">{{ t('admin.title') }}</NuxtLink>
    <button v-if="me" class="link" type="button" @click="logout">{{ t('nav.logout') }}</button>
    <LanguageSwitcher v-if="!domainLocale" />
  </footer>
</template>
