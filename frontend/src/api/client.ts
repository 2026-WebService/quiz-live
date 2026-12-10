export interface Tokens {
  accessToken: string
  refreshToken: string
  tokenType: string
  exprTime: number
}

const TOKEN_KEY = 'quiz-live:tokens'
const BASE_URL = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/$/, '')
export const apiUrl = (path: string) => `${BASE_URL}${path.startsWith('/') ? path : `/${path}`}`
let refreshPromise: Promise<Tokens> | null = null

export function getTokens(): Tokens | null {
  try {
    const value = sessionStorage.getItem(TOKEN_KEY)
    return value ? JSON.parse(value) as Tokens : null
  } catch {
    return null
  }
}

export function setTokens(tokens: Tokens): void {
  sessionStorage.setItem(TOKEN_KEY, JSON.stringify(tokens))
  window.dispatchEvent(new Event('quiz-live:auth-changed'))
}

export function clearTokens(): void {
  sessionStorage.removeItem(TOKEN_KEY)
  window.dispatchEvent(new Event('quiz-live:auth-changed'))
}

function apiError(response: Response, body: unknown) {
  const details = body && typeof body === 'object' ? body as Record<string, unknown> : {}
  const statusName = response.statusText || ({ 401: 'UNAUTHORIZED', 403: 'FORBIDDEN', 404: 'NOT_FOUND' } as Record<number, string>)[response.status] || 'ERROR'
  return {
    httpStatus: `${response.status} ${statusName.toUpperCase()}`,
    code: typeof details.code === 'string' ? details.code : 'HTTP_ERROR',
    message: typeof details.message === 'string' ? details.message : '요청을 처리하지 못했습니다.',
  }
}

async function parseResponse<T>(response: Response): Promise<T> {
  if (response.status === 204) return undefined as T
  const body: unknown = await response.json().catch(() => null)
  if (!response.ok) throw apiError(response, body)
  return body as T
}

async function refreshTokens(): Promise<Tokens> {
  if (refreshPromise) return refreshPromise
  const current = getTokens()
  if (!current) throw new Error('No refresh token')
  refreshPromise = (async () => {
    try {
      const response = await fetch(`${BASE_URL}/auth/token/refresh`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken: current.refreshToken }),
      })
      const next = await parseResponse<Tokens>(response)
      setTokens(next)
      return next
    } catch (error) {
      clearTokens()
      throw error
    } finally {
      refreshPromise = null
    }
  })()
  return refreshPromise
}

export async function request<T>(path: string, init: RequestInit = {}, authenticated = true, retryInit?: (tokens: Tokens) => RequestInit): Promise<T> {
  async function send(accessToken: string | null, options: RequestInit) {
    const headers = Object.fromEntries(new Headers(options.headers).entries())
    if (options.body && !(options.body instanceof FormData) && !Object.keys(headers).some((key) => key.toLowerCase() === 'content-type')) {
      headers['Content-Type'] = 'application/json'
    }
    if (authenticated && accessToken) headers.Authorization = `Bearer ${accessToken}`
    return fetch(`${BASE_URL}${path}`, { ...options, headers })
  }

  const current = getTokens()
  if (authenticated && !current) throw { httpStatus: '401 UNAUTHORIZED', code: 'UNAUTHORIZED', message: '로그인이 필요합니다.' }
  let response: Response
  try {
    response = await send(current?.accessToken ?? null, init)
    if (authenticated && response.status === 401 && current?.refreshToken) {
      const next = await refreshTokens()
      response = await send(next.accessToken, retryInit?.(next) ?? init)
      if (response.status === 401) clearTokens()
    }
  } catch (error) {
    if (error && typeof error === 'object' && 'httpStatus' in error) throw error
    throw { httpStatus: 'NETWORK_ERROR', code: 'NETWORK_ERROR', message: '서버에 연결하지 못했습니다.' }
  }
  return parseResponse<T>(response)
}

export async function requestBlob(path: string): Promise<Blob> {
  const send = () => fetch(apiUrl(path), { headers: { Authorization: `Bearer ${getTokens()?.accessToken ?? ''}` } })
  let response = await send()
  if (response.status === 401) {
    await request('/users/me')
    response = await send()
  }
  if (!response.ok) throw apiError(response, await response.json().catch(() => null))
  return response.blob()
}
