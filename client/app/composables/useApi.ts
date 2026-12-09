// All calls to the game server go through api(). It sends the session cookie, adds the CSRF token
// Spring Security expects on POST/PUT/DELETE, and turns error bodies into an ApiError with a translatable code.

export interface FieldError {
  field: string
  code: string
}

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    public fields: FieldError[] = [],
  ) {
    super(code)
  }
}

function xsrfToken(): string | undefined {
  const match = document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]+)/)
  return match?.[1] ? decodeURIComponent(match[1]) : undefined
}

let csrfRequest: Promise<unknown> | null = null

async function ensureCsrfToken() {
  if (xsrfToken()) return
  csrfRequest ??= $fetch('/api/auth/csrf', { credentials: 'include' }).finally(() => {
    csrfRequest = null
  })
  await csrfRequest
}

export async function api<T>(path: string, options: { method?: 'GET' | 'POST' | 'PUT' | 'DELETE'; body?: unknown } = {}): Promise<T> {
  const method = options.method ?? 'GET'
  const headers: Record<string, string> = {}
  if (method !== 'GET') {
    await ensureCsrfToken()
    const token = xsrfToken()
    if (token) headers['X-XSRF-TOKEN'] = token
  }
  try {
    return await $fetch<T>(path, {
      method,
      body: options.body as Record<string, unknown> | undefined,
      headers,
      credentials: 'include',
    })
  } catch (e: unknown) {
    const err = e as { status?: number; statusCode?: number; data?: { code?: string; fields?: FieldError[] } }
    const status = err.status ?? err.statusCode ?? 0
    if (err.data?.code) throw new ApiError(status, err.data.code, err.data.fields ?? [])
    throw new ApiError(status, status === 0 ? 'network' : 'unknown')
  }
}

/** Translation key for an error, falling back to a generic message for codes the client doesn't know yet. */
export function errorKey(error: unknown): string {
  if (error instanceof ApiError) return `errors.${error.code}`
  return 'errors.unknown'
}
