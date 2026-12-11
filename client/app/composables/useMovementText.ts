import type { MovementView, VillageRef } from '~/utils/army'
import { daysFrom } from '~/utils/movements'

// Texts for a troop movement: its one-line label ("Attack on X (1|2)") and its arrival on the device's clock.
export function useMovementText() {
  const { t, locale } = useI18n()
  const displayName = useVillageName()

  function villageName(v: VillageRef) {
    return `${displayName(v.name)} ${t('village.coords', { x: v.x, y: v.y })}`
  }

  function label(m: MovementView) {
    if (m.direction === 'returning') return t('army.returningFrom', { village: villageName(m.from) })
    if (m.direction === 'incoming') {
      if (m.kind === 'trade') return t('army.incomingTrade', { village: villageName(m.from) })
      return m.kind === 'attack'
        ? t('army.incomingAttack', { village: villageName(m.from) })
        : t('army.incomingSupport', { village: villageName(m.from) })
    }
    if (m.kind === 'trade') return t('army.tradeTo', { village: villageName(m.to) })
    return m.kind === 'attack'
      ? t('army.attackOn', { village: villageName(m.to) })
      : t('army.supportFor', { village: villageName(m.to) })
  }

  // "today 13:47:28", "tomorrow 08:57:46" or a date; nowMs and offsetMs as in useVillageState.
  function arrival(iso: string, nowMs: number, offsetMs: number) {
    const at = Date.parse(iso) - offsetMs
    const time = new Date(at).toLocaleTimeString(locale.value, { hour: '2-digit', minute: '2-digit', second: '2-digit' })
    const days = daysFrom(nowMs, at)
    if (days === 0) return t('movement.today', { time })
    if (days === 1) return t('movement.tomorrow', { time })
    return `${new Date(at).toLocaleDateString(locale.value, { day: 'numeric', month: 'numeric' })} ${time}`
  }

  return { villageName, label, arrival }
}
