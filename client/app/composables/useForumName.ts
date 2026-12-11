// A forum's name: the one leaders gave it, or the translated name of a default forum.
export function useForumName() {
  const { t } = useI18n()
  return (f: { name: string | null; defaultKey: string | null }) => f.name ?? t(`tribe.forum.default.${f.defaultKey}`)
}
