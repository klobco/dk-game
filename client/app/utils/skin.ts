// Every image in the game is referenced by a key such as "building.sawmill" or "resource.ore".
// A skin is a manifest that maps keys to files. A skin may cover only some keys; the rest fall back to the default skin.

export const DEFAULT_SKIN = 'default'
export const MISSING_ICON = 'icons/missing.svg'

export interface SkinManifest {
  name: string
  icons: Record<string, string>
}

export function resolveIcon(
  key: string,
  skinName: string,
  skins: Record<string, SkinManifest | undefined>,
): string {
  const chosen = skins[skinName]?.icons[key]
  if (chosen) return `/skins/${skinName}/${chosen}`
  const fallback = skins[DEFAULT_SKIN]?.icons[key]
  if (fallback) return `/skins/${DEFAULT_SKIN}/${fallback}`
  return `/skins/${DEFAULT_SKIN}/${MISSING_ICON}`
}
