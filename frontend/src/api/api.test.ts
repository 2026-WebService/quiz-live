import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createCourse, createQuestion, deleteQuestion, getActiveLiveSession, getCourse, getCourseMembers, getMyCourses, getQuestions, getVideos, joinCourse } from './api'
import { setTokens } from './client'
import type { CourseResponse } from '../types'

beforeEach(() => { sessionStorage.clear(); setTokens({ accessToken: 'access', refreshToken: 'refresh', tokenType: 'Bearer', exprTime: 3600 }) })
afterEach(() => vi.unstubAllGlobals())

it('uses the server for course list, detail, members, create, and join', async () => {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ courseId: 3 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)

  await getMyCourses(); await getCourse(3); await getCourseMembers(3)
  await createCourse('수업', '설명'); await joinCourse('abc123')

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
    '/api/v1/courses', '/api/v1/courses/3', '/api/v1/courses/3/members', '/api/v1/courses', '/api/v1/courses/join',
  ])
  expect(JSON.parse(fetchMock.mock.calls[3][1].body)).toEqual({ title: '수업', description: '설명' })
  expect(JSON.parse(fetchMock.mock.calls[4][1].body)).toEqual({ joinCode: 'ABC123' })
})

it('loads active session from the course returned by C2', async () => {
  const courses = [{ courseId: 3, activeSessionId: 8 }] as CourseResponse[]
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify([{ sessionId: 8, courseId: 3, status: 'PLAYING' }]), { status: 200 })))

  await expect(getActiveLiveSession(courses)).resolves.toMatchObject({ sessionId: 8, status: 'PLAYING' })
  expect(fetch).toHaveBeenCalledWith('/api/v1/live-sessions?courseId=3', expect.anything())
  await expect(getActiveLiveSession([{ courseId: 3, activeSessionId: null }] as CourseResponse[])).resolves.toBeNull()
})

it('uses real video and question endpoints including request body', async () => {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ questionId: 9 }), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  await getVideos(3); await getQuestions(5)
  await createQuestion(5, { type: 'MCQ', title: '제목', content: '내용', timeLimitSec: 60, choices: ['A', 'B'], answerIndex: 1 })
  await deleteQuestion(9)

  expect(fetchMock.mock.calls.map(([url]) => url)).toEqual([
    '/api/v1/videos?courseId=3', '/api/v1/videos/5/questions', '/api/v1/videos/5/questions', '/api/v1/questions/9',
  ])
  expect(JSON.parse(fetchMock.mock.calls[2][1].body)).toMatchObject({ answerIndex: 1, choices: ['A', 'B'] })
  expect(fetchMock.mock.calls[3][1].method).toBe('DELETE')
})
