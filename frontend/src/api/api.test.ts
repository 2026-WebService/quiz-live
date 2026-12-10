import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createCourse, createLiveSession, createQuestion, deleteQuestion, getActiveLiveSession, getCourse, getCourseMembers, getMyCourses, getQuestions, getVideos, joinCourse, openLiveQuiz, submitCode, submitDrawing, uploadVideo } from './api'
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

it('finds the latest active session across joined courses', async () => {
  const fetchMock = vi.fn()
    .mockResolvedValueOnce(new Response(JSON.stringify([{ sessionId: 8, courseId: 3, createdAt: '2026-01-01T00:00:00Z' }]), { status: 200 }))
    .mockResolvedValueOnce(new Response(JSON.stringify([{ sessionId: 12, courseId: 4, createdAt: '2026-01-02T00:00:00Z' }]), { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  const courses = [{ courseId: 3, activeSessionId: 8 }, { courseId: 4, activeSessionId: 12 }] as CourseResponse[]
  await expect(getActiveLiveSession(courses)).resolves.toMatchObject({ sessionId: 12 })
})

it('sends uploads and drawing submissions as multipart without a JSON content type', async () => {
  const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ videoId: 5, submissionId: 9, status: 'PENDING' }), { status: 202 }))
  vi.stubGlobal('fetch', fetchMock)
  await uploadVideo(3, new File(['video'], 'lecture.mp4', { type: 'video/mp4' }), '강의', '설명')
  await submitDrawing(7, new File(['image'], 'answer.png', { type: 'image/png' }))
  expect(fetchMock.mock.calls[0][1].body).toBeInstanceOf(FormData)
  expect(fetchMock.mock.calls[0][1].body.get('courseId')).toBe('3')
  expect(fetchMock.mock.calls[0][1].headers['Content-Type']).toBeUndefined()
  expect(fetchMock.mock.calls[1][1].body.get('image').name).toBe('answer.png')
})

it('uses the backend live and code submission contracts', async () => {
  const fetchMock = vi.fn().mockResolvedValue(new Response('{}', { status: 200 }))
  vi.stubGlobal('fetch', fetchMock)
  await createLiveSession(5); await openLiveQuiz(8, 9); await submitCode(10, 'PYTHON', 'print(1)')
  expect(JSON.parse(fetchMock.mock.calls[0][1].body)).toEqual({ videoId: 5 })
  expect(JSON.parse(fetchMock.mock.calls[1][1].body)).toEqual({ questionId: 9 })
  expect(JSON.parse(fetchMock.mock.calls[2][1].body)).toEqual({ language: 'PYTHON', sourceCode: 'print(1)' })
})
