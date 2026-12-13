// An in-game confirmation dialog instead of the browser's window.confirm.
// `await confirm({ text, ok, danger })` resolves true when the player confirms. ConfirmDialog (in app.vue) shows it.
export interface ConfirmRequest {
  text: string
  /** Label of the confirm button; defaults to "Confirm". */
  ok?: string
  /** A destructive action: the confirm button is red. */
  danger?: boolean
}

interface Pending extends ConfirmRequest { resolve: (yes: boolean) => void }

export function useConfirmState() {
  return useState<Pending | null>('confirm-dialog', () => null)
}

export function useConfirm() {
  const pending = useConfirmState()
  return (request: ConfirmRequest | string) => new Promise<boolean>((resolve) => {
    pending.value?.resolve(false)
    pending.value = { ...(typeof request === 'string' ? { text: request } : request), resolve }
  })
}
