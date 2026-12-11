import type { Role, User } from '../types'
import { clearTokens, getTokens, request, setTokens } from './client'
import type { Tokens } from './client'

export interface AuthTokens extends Tokens { role: Role | 'NOT_REGISTERED' | 'ADMIN' }

export async function loginWithGoogle(idToken: string): Promise<AuthTokens> {
  const result = await request<AuthTokens>('/auth/oauth2/google', {
    method: 'POST', body: JSON.stringify({ idToken }),
  }, false)
  setTokens(result)
  return result
}

export const getDemoLoginEnabled = () => request<{ enabled: boolean }>('/auth/demo', {}, false).then((result) => result.enabled)

/** 시연용 로그인 (서버에서 DEMO_LOGIN_ENABLED가 켜져 있을 때만 동작) */
export async function loginAsDemo(role: 'PROFESSOR' | 'STUDENT'): Promise<AuthTokens> {
  const result = await request<AuthTokens>('/auth/demo', {
    method: 'POST', body: JSON.stringify({ role }),
  }, false)
  setTokens(result)
  return result
}

export async function selectRole(role: Role): Promise<AuthTokens> {
  const result = await request<AuthTokens>('/users/me/role', {
    method: 'POST', body: JSON.stringify({ role }),
  })
  setTokens(result)
  return result
}

export function getMe(): Promise<User> {
  return request<User>('/users/me')
}

export async function logout(): Promise<void> {
  const current = getTokens()
  try {
    if (current) await request<void>('/auth/logout', {
      method: 'POST', body: JSON.stringify({ refreshToken: current.refreshToken }),
    }, true, (next) => ({ method: 'POST', body: JSON.stringify({ refreshToken: next.refreshToken }) }))
  } finally {
    clearTokens()
  }
}
