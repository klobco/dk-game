import { describe, expect, it } from 'vitest'
import { formatDuration } from '../app/utils/format'

describe('formatDuration', () => {
  it('formats as h:mm:ss', () => {
    expect(formatDuration(0)).toBe('0:00:00')
    expect(formatDuration(570)).toBe('0:09:30')
    expect(formatDuration(3 * 3600 + 5)).toBe('3:00:05')
  })
})
