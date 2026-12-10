import { describe, expect, it } from 'vitest'
import { localeForHost, parseDomainLocales } from '../app/utils/domainLocale'

describe('language by domain', () => {
  it('uses the top-level domain', () => {
    expect(localeForHost('www.hra.cz')).toBe('cs')
    expect(localeForHost('hra.sk')).toBe('sk')
    expect(localeForHost('www.hra.com:443')).toBe('en')
  })
  it('lets explicit hosts win and leaves others open', () => {
    expect(localeForHost('play.example.eu', { 'play.example.eu': 'sk' })).toBe('sk')
    expect(localeForHost('www.hra.com', { 'hra.com': 'cs' })).toBe('cs')
    expect(localeForHost('localhost:3000')).toBeNull()
    expect(localeForHost('51-21-34-232.sslip.io')).toBeNull()
  })
  it('reads the setting from JSON', () => {
    expect(parseDomainLocales('{"a.eu":"en"}')).toEqual({ 'a.eu': 'en' })
    expect(parseDomainLocales('nope')).toEqual({})
  })
})
