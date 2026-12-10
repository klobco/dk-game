import { localeForHost, parseDomainLocales, type GameLocale } from '~/utils/domainLocale'

// Sets the language from the domain before any page shows. useDomainLocale() tells the rest of the app
// whether the domain decided it (then the account's saved language and the switcher are not used).
export default defineNuxtPlugin(async (nuxtApp) => {
  const config = useRuntimeConfig()
  const fixed = localeForHost(window.location.host, parseDomainLocales(config.public.domainLocales))
  useState<GameLocale | null>('domain-locale', () => fixed)
  if (fixed && nuxtApp.$i18n.locale.value !== fixed) await nuxtApp.$i18n.setLocale(fixed)
})
