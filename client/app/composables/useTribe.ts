import type { TribeHome, TribePermission } from '~/utils/tribe'

// The player's own tribe, shared by the tribe tabs. Every action answers with the new state.
export function useTribe() {
  const { village } = useVillageState()
  const worldId = computed(() => village.value?.worldId ?? 1)
  const home = useState<TribeHome | null>(`tribe-home-${worldId.value}`, () => null)
  const error = ref<unknown>(null)
  const busy = ref(false)

  async function load() {
    try {
      home.value = await api<TribeHome>(`/api/worlds/${worldId.value}/tribe`)
      error.value = null
    } catch (e) {
      error.value = e
    }
  }

  async function act(method: 'POST' | 'PUT' | 'DELETE', path: string, body?: unknown) {
    busy.value = true
    error.value = null
    try {
      home.value = await api<TribeHome>(`/api/worlds/${worldId.value}${path}`, { method, body })
      return true
    } catch (e) {
      error.value = e
      return false
    } finally {
      busy.value = false
    }
  }

  const can = (p: TribePermission) => home.value?.permissions.includes(p) ?? false

  return { home, error, busy, worldId, load, act, can }
}
