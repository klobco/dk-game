import { DEFAULT_SKIN, resolveIcon, type SkinManifest } from '~/utils/skin'

/** Loads the player's skin manifest (and the default one as fallback) and resolves image keys to URLs. */
export function useSkin() {
  const skins = useState<Record<string, SkinManifest | undefined>>('skins', () => ({}))
  const { me } = useAuth()
  const skinName = computed(() => me.value?.skin ?? DEFAULT_SKIN)

  async function ensureLoaded(name: string) {
    if (name in skins.value) return
    skins.value = { ...skins.value, [name]: undefined }
    try {
      const manifest = await $fetch<SkinManifest>(`/skins/${name}/manifest.json`)
      skins.value = { ...skins.value, [name]: manifest }
    } catch {
      // A broken skin must never break the game: keys fall back to the default skin.
    }
  }

  watchEffect(() => {
    ensureLoaded(DEFAULT_SKIN)
    ensureLoaded(skinName.value)
  })

  function icon(key: string) {
    return resolveIcon(key, skinName.value, skins.value)
  }

  return { icon }
}
