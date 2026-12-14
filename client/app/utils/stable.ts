// A computed value that keeps its old result while the new one has the same content. Screens that read the
// village clock (it ticks every second) through one of these re-render only when what they show really changes.
export function stableComputed<T>(get: () => T) {
  return computed<T>((old) => {
    const value = get()
    return old !== undefined && JSON.stringify(old) === JSON.stringify(value) ? old : value
  })
}
