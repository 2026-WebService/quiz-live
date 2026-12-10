import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { getMe, loginWithGoogle, logout, selectRole } from './auth'
import { getTokens, setTokens } from './client'

beforeEach(() => sessionStorage.clear())
afterEach(() => vi.unstubAllGlobals())

it('exchanges a Google ID token and stores backend tokens', async () => {
  const result = { role: 'STUDENT', accessToken: 'access', refreshToken: 'refresh', tokenType: 'Bearer', exprTime: 3600 }
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify(result), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  await expect(loginWithGoogle('google-id')).resolves.toEqual(result)
  expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ idToken: 'google-id' })
  expect(getTokens()?.accessToken).toBe('access')
})

it('selects a role with the provisional token and replaces it', async () => {
  setTokens({ accessToken: 'provisional', refreshToken: 'old', tokenType: 'Bearer', exprTime: 3600 })
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ role: 'PROFESSOR', accessToken: 'new', refreshToken: 'new-refresh', tokenType: 'Bearer', exprTime: 3600 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  await selectRole('PROFESSOR')
  expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe('Bearer provisional')
  expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ role: 'PROFESSOR' })
  expect(getTokens()?.accessToken).toBe('new')
})

it('loads the signed-in user and revokes the refresh token on logout', async () => {
  setTokens({ accessToken: 'access', refreshToken: 'refresh', tokenType: 'Bearer', exprTime: 3600 })
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(JSON.stringify({ userId: 4, email: 'student@example.com', name: '학생', profileImageUrl: null, role: 'STUDENT' }), { status: 200 }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }))
  vi.stubGlobal('fetch', fetchMock)

  await expect(getMe()).resolves.toMatchObject({ userId: 4, name: '학생' })
  await logout()
  expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/auth/logout')
  expect(getTokens()).toBeNull()
})

it('logs out with the rotated refresh token after an expired access token', async () => {
  setTokens({ accessToken: 'expired', refreshToken: 'old-refresh', tokenType: 'Bearer', exprTime: 3600 })
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response('{}', { status: 401 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'new-access', refreshToken: 'new-refresh', tokenType: 'Bearer', exprTime: 3600 }), { status: 200 }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }))
  vi.stubGlobal('fetch', fetchMock)

  await logout()
  expect(fetchMock.mock.calls[2][1].headers.Authorization).toBe('Bearer new-access')
  expect(JSON.parse(fetchMock.mock.calls[2][1].body)).toEqual({ refreshToken: 'new-refresh' })
  expect(getTokens()).toBeNull()
})
