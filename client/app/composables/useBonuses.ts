// Bonus village kinds of a world and what they give, loaded once per world.
export interface BonusDef { timber: number; stone: number; ore: number; storage: number; population: number; recruit: number }

const cache = new Map<number, Promise<Record<string, BonusDef>>>()
const EFFECTS = ['timber', 'stone', 'ore', 'storage', 'population', 'recruit'] as const

export function useBonuses(worldId: () => number | null | undefined) {
  const { t } = useI18n()
  const defs = ref<Record<string, BonusDef>>({})

  watch(worldId, async (id) => {
    if (!id) return
    if (!cache.has(id)) cache.set(id, api<Record<string, BonusDef>>(`/api/worlds/${id}/bonuses`).catch(() => ({})))
    defs.value = await cache.get(id)!
  }, { immediate: true })

  /** "+100 % wood" style text for a bonus key; several effects are joined with commas. */
  function bonusText(key: string | null | undefined): string {
    if (!key) return ''
    const def = defs.value[key]
    if (!def) return t('bonus.unknown')
    return EFFECTS.filter(e => def[e] > 0).map(e => t(`bonus.effect.${e}`, { pct: Math.round(def[e] * 100) })).join(', ')
  }

  return { defs, bonusText }
}
