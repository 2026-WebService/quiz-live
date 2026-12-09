import { render, screen } from '@testing-library/react'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import App from './App'
import { setTokens } from './api/client'

beforeEach(() => { sessionStorage.clear(); window.location.hash = '#/courses' })
afterEach(() => vi.unstubAllGlobals())

it('shows sign in instead of mock professor data without a session', async () => {
  render(<App />)
  expect(await screen.findByRole('heading', { name: '로그인' })).toBeInTheDocument()
  expect(screen.queryByText('김교수')).not.toBeInTheDocument()
})

it('restores the backend user and shows their real course list', async () => {
  setTokens({ accessToken: 'access', refreshToken: 'refresh', tokenType: 'Bearer', exprTime: 3600 })
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(JSON.stringify({ userId: 2, email: 'student@example.com', name: '서학생', profileImageUrl: null, role: 'STUDENT' }), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  render(<App />)
  expect(await screen.findByText(/서학생님/)).toBeInTheDocument()
  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual(['/api/v1/users/me', '/api/v1/courses'])
})
