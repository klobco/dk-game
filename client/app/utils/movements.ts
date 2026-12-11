import { distance } from './map'
import { travelSeconds, type MovementView, type UnitSpeed } from './army'

// Splits a village's movements for the overview: armies of other villages coming here, and this village's own
// armies (on the way out or coming home). Merchants are left out; the Troops screen still lists them.
export function splitMovements(movements: MovementView[]): { incoming: MovementView[]; own: MovementView[] } {
  const troops = movements.filter(m => m.kind !== 'trade' && m.kind !== 'trade_return')
  const byArrival = (a: MovementView, b: MovementView) => Date.parse(a.arrivesAt) - Date.parse(b.arrivesAt)
  return {
    incoming: troops.filter(m => m.direction === 'incoming').sort(byArrival),
    own: troops.filter(m => m.direction !== 'incoming').sort(byArrival),
  }
}

/** Calendar days from one moment to another on the device's local clock: 0 today, 1 tomorrow. */
export function daysFrom(fromMs: number, toMs: number): number {
  const day = (ms: number) => {
    const d = new Date(ms)
    return Date.UTC(d.getFullYear(), d.getMonth(), d.getDate())
  }
  return Math.round((day(toMs) - day(fromMs)) / 86_400_000)
}

export interface UnitTravel {
  key: string
  seconds: number
  matches: boolean
}

// How long each unit needs from the army's origin to its target. The slowest unit sets an army's pace, so the
// unit whose time equals the army's real travel time is the slowest one in it.
export function travelTable(m: MovementView, speeds: UnitSpeed[]): UnitTravel[] {
  const tiles = distance(m.from.x, m.from.y, m.to.x, m.to.y)
  const actual = Math.round((Date.parse(m.arrivesAt) - Date.parse(m.departsAt)) / 1000)
  return speeds
    .filter(s => s.minutesPerTile > 0)
    .map(s => {
      const seconds = travelSeconds({ [s.key]: 1 }, [s], tiles)
      return { key: s.key, seconds, matches: Math.abs(seconds - actual) <= 1 }
    })
    .sort((a, b) => a.seconds - b.seconds)
}
