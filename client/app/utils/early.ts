// Requests started while the app is still starting up, so they run side by side instead of one after another
// (script -> login check -> page script -> village -> skin). The code that needs the answer takes it once with
// takeEarly(); an answer older than MAX_AGE_MS is not used, so a later load always asks the server again.

const MAX_AGE_MS = 10_000

const started = new Map<string, { at: number; result: Promise<unknown> }>()

/** Starts fetch() now and keeps its promise under key. Errors stay in the promise for whoever takes it. */
export function startEarly(key: string, fetch: () => Promise<unknown>, now = Date.now()) {
  if (started.has(key)) return
  const result = fetch()
  result.catch(() => {}) // Nobody may take it (e.g. a redirect to login): don't report it as unhandled.
  started.set(key, { at: now, result })
}

/** The early request for key, once; undefined when none was started or it is too old. */
export function takeEarly<T>(key: string, now = Date.now()): Promise<T> | undefined {
  const entry = started.get(key)
  if (!entry) return undefined
  started.delete(key)
  return now - entry.at <= MAX_AGE_MS ? (entry.result as Promise<T>) : undefined
}

/** The village id of a village screen path such as /village/12/building/keep, or null. */
export function villageIdOf(path: string): string | null {
  return path.match(/^\/village\/(\d+)(?:\/|$)/)?.[1] ?? null
}
