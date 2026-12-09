import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { clearTokens, request, setTokens } from './client'

const tokens = { accessToken: 'old-access', refreshToken: 'old-refresh', tokenType: 'Bearer', exprTime: 3600 }

beforeEach(() => sessionStorage.clear())
afterEach(() => vi.unstubAllGlobals())

it('sends the access token to protected endpoints', async () => {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ courseId: 7 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  setTokens(tokens)

  await expect(request<{ courseId: number }>('/courses/7')).resolves.toEqual({ courseId: 7 })
  expect(fetchMock).toHaveBeenCalledWith('/api/v1/courses/7', expect.objectContaining({
    headers: expect.objectContaining({ Authorization: 'Bearer old-access' }),
  }))
})

it('rotates refresh token and retries a request after expiration', async () => {
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(JSON.stringify({ code: 'TOKEN_EXPIRED', message: 'expired' }), { status: 401 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ accessToken: 'new-access', refreshToken: 'new-refresh', tokenType: 'Bearer', exprTime: 3600 }), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify({ courseId: 7 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  setTokens(tokens)

  await expect(request<{ courseId: number }>('/courses/7')).resolves.toEqual({ courseId: 7 })
  expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/auth/token/refresh')
  expect(JSON.parse(fetchMock.mock.calls[1][1].body)).toEqual({ refreshToken: 'old-refresh' })
  expect(fetchMock.mock.calls[2][1].headers.Authorization).toBe('Bearer new-access')
  expect(JSON.parse(sessionStorage.getItem('quiz-live:tokens')!)).toMatchObject({ refreshToken: 'new-refresh' })
})

it('clears auth when refresh fails', async () => {
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response('{}', { status: 401 }))
    .mockResolvedValueOnce(new Response('{}', { status: 401 }))
  vi.stubGlobal('fetch', fetchMock)
  setTokens(tokens)

  await expect(request('/courses')).rejects.toMatchObject({ httpStatus: '401 UNAUTHORIZED' })
  expect(sessionStorage.getItem('quiz-live:tokens')).toBeNull()
  clearTokens()
})
