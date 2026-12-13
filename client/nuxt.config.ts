// Single-page app: the server (Spring Boot) holds all game logic; this client only shows state and sends requests.
export default defineNuxtConfig({
  compatibilityDate: '2026-12-01',
  ssr: false,
  devtools: { enabled: false },
  modules: ['@nuxtjs/i18n'],
  css: ['@fontsource-variable/source-sans-3/wght.css', '@fontsource-variable/source-sans-3/wght-italic.css', '@fontsource-variable/alegreya/wght.css', '@fontsource-variable/alegreya/wght-italic.css', '~/assets/main.css'],
  app: {
    head: {
      title: 'DK game',
      meta: [{ name: 'viewport', content: 'width=device-width, initial-scale=1' }],
    },
  },
  i18n: {
    strategy: 'no_prefix',
    defaultLocale: 'en',
    locales: [
      { code: 'en', language: 'en-GB', name: 'English', file: 'en.json' },
      { code: 'sk', language: 'sk-SK', name: 'Slovenčina', file: 'sk.json' },
      { code: 'cs', language: 'cs-CZ', name: 'Čeština', file: 'cs.json' },
    ],
    detectBrowserLanguage: {
      useCookie: true,
      cookieKey: 'dk_locale',
      fallbackLocale: 'en',
    },
  },
  runtimeConfig: {
    public: {
      // Extra host -> language entries as JSON, e.g. {"play.example.eu":"sk"} (env NUXT_PUBLIC_DOMAIN_LOCALES when building).
      // .cz, .sk and .com domains need no entry.
      domainLocales: '',
    },
  },
  nitro: {
    devProxy: {
      '/api': { target: 'http://localhost:8080/api', changeOrigin: true },
    },
  },
})
