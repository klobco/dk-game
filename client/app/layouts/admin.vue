<script setup lang="ts">
// The admin portal: its own menu, plain readable tables, the same footer as the game.
const { t } = useI18n()
const links = [
  { to: '/admin', key: 'overview', exact: true },
  { to: '/admin/worlds', key: 'worlds' },
  { to: '/admin/accounts', key: 'accounts' },
  { to: '/admin/log', key: 'log' },
]
</script>

<template>
  <div class="shell">
    <header class="title-bar admin-bar">
      <NuxtLink to="/admin" class="brand">{{ t('app.title') }} · {{ t('admin.title') }}</NuxtLink>
      <nav class="admin-nav">
        <NuxtLink v-for="l in links" :key="l.to" :to="l.to" :exact-active-class="l.exact ? 'active' : undefined"
          :active-class="l.exact ? undefined : 'active'" class="top-link">{{ t(`admin.nav.${l.key}`) }}</NuxtLink>
        <NuxtLink to="/worlds" class="top-link back">← {{ t('admin.nav.game') }}</NuxtLink>
      </nav>
    </header>
    <main class="content admin-content">
      <section class="card">
        <slot />
      </section>
    </main>
    <GameFooter />
  </div>
</template>

<style scoped>
.admin-bar { flex-wrap: wrap; gap: .5rem 1.5rem; }
.admin-nav { display: flex; flex-wrap: wrap; gap: .3rem; }
.top-link {
  color: #f7e6be; text-decoration: none; font-weight: 700; padding: .35rem .8rem; border-radius: 9px;
  border: 1px solid transparent;
}
.top-link:hover { border-color: #c3913f; }
.top-link.active { background: rgba(255, 230, 180, .15); border-color: #f0c873; }
.back { opacity: .85; }
.admin-content { max-width: 1200px; }
</style>
