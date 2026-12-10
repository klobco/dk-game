import type { GameLocale } from '~/utils/domainLocale'

/** The language fixed by the domain, or null where players pick it themselves. */
export function useDomainLocale() {
  return useState<GameLocale | null>('domain-locale', () => null)
}
