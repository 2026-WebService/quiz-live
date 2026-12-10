import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import LiveSessionPage from './LiveSessionPage'
import { controlPlayback, getLiveSession, getChatMessages, getQuestions, getQuizResults, getSubmissions, startLiveSession, submitChoice } from '../api/api'
import type { CourseResponse, LiveSessionSnapshot, User } from '../types'

vi.mock('../api/api', () => ({
  getLiveSession: vi.fn(), getChatMessages: vi.fn(), getQuestions: vi.fn(), getQuizResults: vi.fn(), getSubmissions: vi.fn(),
  startLiveSession: vi.fn(), controlPlayback: vi.fn(), submitChoice: vi.fn(), getSubmissionResult: vi.fn(),
}))
vi.mock('../api/liveSocket', () => ({ connectLiveSocket: () => ({ sendChat: vi.fn(), close: vi.fn() }) }))
vi.mock('../components/HlsPlayer', () => ({ default: () => <div>영상 플레이어</div> }))

const course = { courseId: 3, title: '강의', activeSessionId: 8 } as CourseResponse
const professor = { userId: 1, role: 'PROFESSOR', name: '교수' } as User
const student = { userId: 2, role: 'STUDENT', name: '학생' } as User
const base = { sessionId: 8, courseId: 3, videoId: 5, hlsUrl: null, scheduledStartAt: null, playback: null, serverTime: '2026-12-09T10:00:00Z' }

beforeEach(() => {
  vi.mocked(getLiveSession).mockReset()
  vi.mocked(getChatMessages).mockResolvedValue({ messages: [], hasNext: false })
  vi.mocked(getQuestions).mockResolvedValue([])
  vi.mocked(getQuizResults).mockResolvedValue({ liveQuizId: 7, type: 'MCQ', closed: false, submittedCount: 0 })
  vi.mocked(getSubmissions).mockResolvedValue([])
})

it('lets the professor start a waiting room through the server', async () => {
  const waiting = { ...base, status: 'WAITING', currentQuiz: null } as LiveSessionSnapshot
  vi.mocked(getLiveSession).mockResolvedValue(waiting)
  vi.mocked(startLiveSession).mockResolvedValue({ ...waiting, status: 'PLAYING' })
  render(<LiveSessionPage course={course} sessionId={8} user={professor} onBack={vi.fn()} onReplay={vi.fn()} />)
  fireEvent.click(await screen.findByRole('button', { name: '수업 시작' }))
  await waitFor(() => expect(startLiveSession).toHaveBeenCalledWith(8))
})

it('submits the selected student choice to the active live quiz', async () => {
  vi.mocked(getLiveSession).mockResolvedValue({ ...base, status: 'QUIZ_OPEN', currentQuiz: {
    liveQuizId: 7, deadlineAt: '2026-12-09T10:01:00Z', mySubmissionId: null,
    question: { questionId: 9, type: 'MCQ', title: '문제', content: '정답을 고르세요', timeLimitSec: 60, choices: ['A', 'B'] },
  } })
  vi.mocked(submitChoice).mockResolvedValue({ submissionId: 11, status: 'DONE', correct: true, submittedAt: '2026-12-09T10:00:10Z' })
  render(<LiveSessionPage course={course} sessionId={8} user={student} onBack={vi.fn()} onReplay={vi.fn()} />)
  fireEvent.click(await screen.findByRole('radio', { name: 'B' }))
  fireEvent.click(screen.getByRole('button', { name: '답안 제출' }))
  await waitFor(() => expect(submitChoice).toHaveBeenCalledWith(7, 1))
})

it('pauses at the current playback position instead of the old anchor', async () => {
  vi.mocked(getLiveSession).mockResolvedValue({ ...base, status: 'PLAYING', currentQuiz: null,
    playback: { playing: true, positionSec: 10, positionUpdatedAt: '2026-12-09T09:59:50Z' },
  })
  vi.mocked(controlPlayback).mockResolvedValue({ playing: false, positionSec: 20, positionUpdatedAt: base.serverTime })
  render(<LiveSessionPage course={course} sessionId={8} user={professor} onBack={vi.fn()} onReplay={vi.fn()} />)
  fireEvent.click(await screen.findByRole('button', { name: '일시정지' }))
  await waitFor(() => expect(controlPlayback).toHaveBeenCalledWith(8, 'PAUSE', expect.any(Number)))
  expect(vi.mocked(controlPlayback).mock.calls[0][2]).toBeGreaterThanOrEqual(20)
})
