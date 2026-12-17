import { startEarly, villageIdOf } from '~/utils/early'
import { DEFAULT_SKIN, manifestUrl } from '~/utils/skin'

// On a phone every round trip costs; without this the first screen waits for one request after another.
// Runs first: starts the login check, the village, the skin manifest and the game layout at once.
export default defineNuxtPlugin({
  name: 'early-load',
  enforce: 'pre',
  setup() {
    const path = window.location.pathname
    if (path.startsWith('/report/')) return // Public share pages don't need a login.
    startEarly('/api/me', () => api('/api/me'))
    const skin = manifestUrl(DEFAULT_SKIN, useRuntimeConfig().app.buildId)
    startEarly(skin, () => $fetch(skin))
    const villageId = villageIdOf(path)
    if (villageId) {
      startEarly(`/api/villages/${villageId}`, () => api(`/api/villages/${villageId}`))
      // The page scripts are preloaded by Nuxt, but its layout only after the login check: fetch it now too.
      import('~/layouts/game.vue').catch(() => {})
    }
  },
})
