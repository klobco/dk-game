// Abandoned villages have no stored name; show a translated label instead.
export function useVillageName() {
  const { t } = useI18n()
  return (name: string | null | undefined) => (name ? name : t('map.abandoned'))
}
