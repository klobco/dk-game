import { collectRefs, NO_TAGS, parseTags, type ResolvedTags } from '~/utils/bbcode'

// Looks up the villages and players that messages mention, in one request for all of them.
export function useTagResolver(worldId: () => number) {
  const tags = ref<ResolvedTags>(NO_TAGS)

  async function resolve(bodies: string[]) {
    const refs = collectRefs(bodies.map(parseTags))
    if (!refs.coords.length && !refs.players.length && !refs.tribes.length) return
    try {
      const found = await api<ResolvedTags>(`/api/worlds/${worldId()}/resolve-tags`, { method: 'POST', body: refs })
      tags.value = {
        villages: { ...tags.value.villages, ...found.villages },
        players: { ...tags.value.players, ...found.players },
        tribes: { ...tags.value.tribes, ...found.tribes },
      }
    } catch {
      // Names are a nicety: without them the tags still show as text.
    }
  }

  return { tags, resolve }
}
