import { takeEarly } from '~/utils/early'
import { DEFAULT_SKIN, manifestUrl, resolveIcon, type SkinManifest } from '~/utils/skin'

/** Loads the player's skin manifest (and the default one as fallback) and resolves image keys to URLs. */
export function useSkin() {
  const skins = useState<Record<string, SkinManifest | undefined>>('skins', () => ({}))
  const { me } = useAuth()
  const buildId = useRuntimeConfig().app.buildId
  const skinName = computed(() => me.value?.skin ?? DEFAULT_SKIN)

  async function ensureLoaded(name: string) {
    if (name in skins.value) return
    skins.value = { ...skins.value, [name]: undefined }
    try {
      const url = manifestUrl(name, buildId)
      const manifest = await (takeEarly<SkinManifest>(url) ?? $fetch<SkinManifest>(url))
      skins.value = { ...skins.value, [name]: manifest }
    } catch {
      // A broken skin must never break the game: keys fall back to the default skin (or the "missing" picture).
      skins.value = { ...skins.value, [name]: { name, icons: {} } }
    }
  }

  watchEffect(() => {
    ensureLoaded(DEFAULT_SKIN)
    ensureLoaded(skinName.value)
  })

  function icon(key: string) {
    return resolveIcon(key, skinName.value, skins.value)
  }

  /** False until the manifests are in, so icons don't flash the "missing" picture (one extra request) first. */
  const ready = computed(() => skins.value[DEFAULT_SKIN] !== undefined && skins.value[skinName.value] !== undefined)

  return { icon, ready }
}
