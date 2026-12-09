import { describe, expect, it } from 'vitest'
import { secondsUntil, serverOffsetMs } from '../app/utils/time'

describe('countdowns', () => {
  it('uses the server clock even when the device clock is off', () => {
    // Device clock is 2 minutes behind the server.
    const received = Date.parse('2027-01-01T11:58:00Z')
    const offset = serverOffsetMs('2027-01-01T12:00:00Z', received)
    expect(offset).toBe(120_000)
    expect(secondsUntil('2027-01-01T12:10:00Z', received, offset)).toBe(600)
    expect(secondsUntil('2027-01-01T12:10:00Z', received + 30_000, offset)).toBe(570)
  })

  it('never goes below zero', () => {
    expect(secondsUntil('2027-01-01T12:00:00Z', Date.parse('2027-01-01T13:00:00Z'), 0)).toBe(0)
  })
})
