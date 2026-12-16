import { takeEarly } from '~/utils/early'

export interface Me {
  id: number
  email: string
  locale: string
  skin: string
  admin: boolean
}

export function useAuth() {
  const me = useState<Me | null>('me', () => null)
  const checked = useState<boolean>('me-checked', () => false)
  // $i18n instead of useI18n(): this composable also runs in route middleware, outside component setup.
  const i18n = useNuxtApp().$i18n
  const locale = i18n.locale
  const setLocale = (code: 'en' | 'sk' | 'cs') => i18n.setLocale(code)

  const domainLocale = useDomainLocale()

  // On a language domain (hra.cz) the domain decides; elsewhere the account's saved language does.
  async function applyAccountLocale(account: Me) {
    if (domainLocale.value) return
    if (account.locale !== locale.value) await setLocale(account.locale as 'en' | 'sk' | 'cs')
  }

  async function load() {
    if (checked.value) return me.value
    try {
      me.value = await (takeEarly<Me>('/api/me') ?? api<Me>('/api/me'))
      await applyAccountLocale(me.value)
    } catch {
      me.value = null
    }
    checked.value = true
    return me.value
  }

  async function login(email: string, password: string) {
    me.value = await api<Me>('/api/auth/login', { method: 'POST', body: { email, password } })
    checked.value = true
    await applyAccountLocale(me.value)
  }

  async function register(email: string, password: string) {
    me.value = await api<Me>('/api/auth/register', { method: 'POST', body: { email, password, locale: locale.value } })
    checked.value = true
  }

  async function logout() {
    await api('/api/auth/logout', { method: 'POST' })
    me.value = null
    await navigateTo('/login')
  }

  /** Switches the interface language and, when logged in, saves it on the account for emails and other devices. */
  async function changeLocale(code: 'en' | 'sk' | 'cs') {
    await setLocale(code)
    if (me.value) me.value = await api<Me>('/api/me/locale', { method: 'PUT', body: { locale: code } })
  }

  return { me, load, login, register, logout, changeLocale }
}
