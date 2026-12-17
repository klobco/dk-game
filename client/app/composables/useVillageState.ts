import { ApiError } from '~/composables/useApi'
import type { InjectionKey } from 'vue'
import { takeEarly } from '~/utils/early'
import { resourcesAfter } from '~/utils/resources'
import { secondsUntil, serverOffsetMs } from '~/utils/time'
import type { VillageView } from '~/utils/village'

// One village's live state, shared by the village shell (menus, resource bar) and whichever screen is open.
export function createVillageState(villageId: () => string | number) {
  const village = ref<VillageView | null>(null)
  const error = ref<unknown>(null)
  const actionError = ref<unknown>(null)
  const busy = ref(false)
  // Resources tick from the moment the response arrived, using the local clock; countdowns use the server's clock.
  const loadedAt = ref(0)
  const offset = ref(0)
  const now = ref(Date.now())
  let timer: ReturnType<typeof setInterval> | undefined
  let refreshing = false

  function show(view: VillageView) {
    village.value = view
    loadedAt.value = Date.now()
    offset.value = serverOffsetMs(view.serverTime, loadedAt.value)
    now.value = loadedAt.value
  }

  async function load() {
    try {
      const path = `/api/villages/${villageId()}`
      show(await (takeEarly<VillageView>(path) ?? api<VillageView>(path)))
      error.value = null
    } catch (e) {
      error.value = e
      // The village is gone (taken by another player): back to the world list, which opens another one.
      if (e instanceof ApiError && e.code === 'village_not_found') await navigateTo('/worlds')
    }
  }

  // Sends an action to /api/villages/{id}{path}; the server answers with the new village state.
  async function act(path: string, options: Parameters<typeof api>[1]) {
    busy.value = true
    actionError.value = null
    try {
      show(await api<VillageView>(`/api/villages/${villageId()}${path}`, options))
      return true
    } catch (e) {
      actionError.value = e
      return false
    } finally {
      busy.value = false
    }
  }

  function start() {
    load()
    timer = setInterval(async () => {
      now.value = Date.now()
      // When a build order or a whole recruit batch finishes, ask the server for the new state.
      // Single units finishing inside a batch are counted locally without a request.
      const v = village.value
      const due = (iso: string) => secondsUntil(iso, now.value, offset.value) === 0
      const first = v?.buildQueue[0]
      const batchDone = v?.recruitQueue.some(o => due(o.finishesAt))
      // Armies arriving are resolved by the server a moment after their time; ask again a second later.
      const arrived = v?.movements.some(m => due(m.arrivesAt) && Date.now() + offset.value - Date.parse(m.arrivesAt) > 1000)
      if (v && !refreshing && ((first && due(first.finishesAt)) || batchDone || arrived)) {
        refreshing = true
        await load()
        refreshing = false
      }
    }, 1000)
  }

  function stop() {
    clearInterval(timer)
  }

  const current = computed(() => {
    const v = village.value
    if (!v) return null
    return resourcesAfter(v.resources, v.productionPerHour, v.storageCapacity, now.value - loadedAt.value)
  })

  const serverNow = computed(() => now.value + offset.value)

  function level(key: string) {
    return village.value?.buildings.find(b => b.key === key)?.level ?? 0
  }

  return { village, error, actionError, busy, now, offset, serverNow, current, load, act, show, start, stop, level }
}

export type VillageState = ReturnType<typeof createVillageState>
export const VILLAGE_STATE: InjectionKey<VillageState> = Symbol('village-state')

export function useVillageState(): VillageState {
  const state = inject(VILLAGE_STATE)
  if (!state) throw new Error('useVillageState() outside the village pages')
  return state
}
