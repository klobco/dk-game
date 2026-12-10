// The language comes from the domain the game is opened on (hra.cz is Czech, hra.sk Slovak, hra.com English).
// Explicit host entries win over the top-level domain. Hosts without a match (localhost, test servers) let the
// player choose the language in the footer instead.

export type GameLocale = 'en' | 'sk' | 'cs'

const BY_TLD: Record<string, GameLocale> = { cz: 'cs', sk: 'sk', com: 'en' }

export function localeForHost(host: string, explicit: Record<string, string> = {}): GameLocale | null {
  const h = host.toLowerCase().replace(/:\d+$/, '').replace(/^www\./, '')
  const fromMap = explicit[h]
  if (fromMap === 'en' || fromMap === 'sk' || fromMap === 'cs') return fromMap
  const tld = h.split('.').pop() ?? ''
  return BY_TLD[tld] ?? null
}

export function parseDomainLocales(raw: unknown): Record<string, string> {
  if (raw && typeof raw === 'object') return raw as Record<string, string>
  if (typeof raw !== 'string' || !raw.trim()) return {}
  try {
    return JSON.parse(raw)
  } catch {
    return {}
  }
}
