<script setup lang="ts">
// The player's tribe: a header with tabs, the tab inside. Without a tribe: found one, or answer invites.
const route = useRoute()
const { t } = useI18n()
const { home, error, load, can } = useTribe()
onMounted(load)

const base = computed(() => `/village/${route.params.id}/tribe`)
const tabs = computed(() => {
  const list = [
    { to: base.value, label: t('tribe.tab.overview'), exact: true },
    { to: `${base.value}/profile`, label: t('tribe.tab.profile') },
    { to: `${base.value}/members`, label: t('tribe.tab.members') },
    { to: `${base.value}/forum`, label: t('tribe.tab.forum') },
    { to: `${base.value}/diplomacy`, label: t('tribe.tab.diplomacy') },
  ]
  if (can('invite')) list.push({ to: `${base.value}/recruitment`, label: t('tribe.tab.recruitment') })
  return list
})
// The shell gives every screen its own route, so a tab is active for its path and everything below it.
function isActive(tab: { to: string; exact?: boolean }) {
  return tab.exact ? route.path === tab.to || route.path === `${tab.to}/` : route.path.startsWith(tab.to)
}
</script>

<template>
  <section class="tribe-page">
    <FormErrors :error="error" />
    <template v-if="home">
      <template v-if="home.tribe">
        <h1>{{ home.tribe.name }} <small class="tag">[{{ home.tribe.tag }}]</small></h1>
        <nav class="tabs">
          <NuxtLink v-for="tab in tabs" :key="tab.to" :to="tab.to" :class="{ active: isActive(tab) }">
            {{ tab.label }}
          </NuxtLink>
        </nav>
        <NuxtPage />
      </template>
      <TribeJoin v-else />
    </template>
  </section>
</template>

<style scoped>
.tribe-page h1 { margin-top: 0; }
.tag { font-size: .8em; color: var(--muted); }
.tabs { display: flex; flex-wrap: wrap; gap: .2rem; margin-bottom: .8rem; border-bottom: 2px solid var(--line); }
.tabs a { padding: .35rem .8rem; text-decoration: none; font-weight: 700; color: #3b2210; border-radius: 4px 4px 0 0; background: rgba(255, 250, 235, .5); }
.tabs a:hover { background: rgba(255, 250, 235, .9); }
.tabs a.active { background: var(--accent); color: var(--accent-ink); }
</style>
