import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getActiveLiveSession, getMyCourses, joinCourse } from '../api/mockApi'
import type { CourseResponse, LiveSessionSummary, User } from '../types'
import CourseListPage from './CourseListPage'

vi.mock('../api/mockApi', () => ({
  createCourse: vi.fn(),
  getActiveLiveSession: vi.fn(),
  getMyCourses: vi.fn(),
  joinCourse: vi.fn(),
}))

const student: User = { userId: 2, name: '이학생', role: 'STUDENT' }
const professor: User = { userId: 1, name: '김교수', role: 'PROFESSOR' }
const courses: CourseResponse[] = [
  {
    courseId: 1,
    title: '웹서비스개발',
    description: '2026-2 · 화 3-4교시',
    professorId: 1,
    professorName: '김교수',
    joinCode: 'VCKSBP',
    createdAt: '2026-09-01T00:00:00Z',
  },
  {
    courseId: 3,
    title: '운영체제',
    description: '2026-2 · 금 5-6교시',
    professorId: 4,
    professorName: '최교수',
    joinCode: 'R9XK4T',
    createdAt: '2026-09-03T00:00:00Z',
  },
]
const liveSession: LiveSessionSummary = {
  liveSessionId: 11,
  courseId: 1,
  startsAt: '2026-12-03T04:00:00Z',
  endsAt: '2026-12-03T05:15:00Z',
  status: 'LIVE',
}

describe('CourseListPage', () => {
  beforeEach(() => {
    window.location.hash = '#/courses'
    vi.mocked(getMyCourses).mockResolvedValue(courses)
    vi.mocked(getActiveLiveSession).mockResolvedValue(liveSession)
    vi.mocked(joinCourse).mockReset()
  })

  it('places the current live class and entry action before the join-code form', async () => {
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)

    const enterButton = await screen.findByRole('button', { name: '라이브 방 입장' })
    const joinInput = screen.getByPlaceholderText('참여 코드 6자리')

    expect(enterButton.compareDocumentPosition(joinInput) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('shows no entry action when there is no active live session', async () => {
    vi.mocked(getActiveLiveSession).mockResolvedValue(null)

    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)

    expect(await screen.findByText('현재 진행 중인 라이브 수업이 없습니다')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '라이브 방 입장' })).not.toBeInTheDocument()
  })

  it('announces a join error and allows another submission', async () => {
    const user = userEvent.setup()
    vi.mocked(joinCourse).mockRejectedValue({
      httpStatus: '404 NOT_FOUND',
      code: 'NOT_FOUND',
      message: '해당 참여 코드의 수업이 없습니다.',
    })
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)
    const input = await screen.findByPlaceholderText('참여 코드 6자리')

    await user.type(input, 'ABCDEF')
    await user.click(screen.getByRole('button', { name: '참여하기' }))
    expect(await screen.findByRole('status')).toHaveTextContent('해당 참여 코드의 수업이 없습니다.')
    await user.click(screen.getByRole('button', { name: '참여하기' }))

    await waitFor(() => expect(joinCourse).toHaveBeenCalledTimes(2))
  })

  it('keeps the professor create-course and question-management actions', async () => {
    vi.mocked(getMyCourses).mockResolvedValue([courses[0]])
    render(<CourseListPage user={professor} onOpenCourse={vi.fn()} />)

    expect(await screen.findByText('새 수업 만들기')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: '문제 관리' })).toBeInTheDocument()
  })

  it('shows a structural loading state without exposing stale actions', () => {
    vi.mocked(getMyCourses).mockReturnValue(new Promise(() => undefined))
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)

    expect(screen.getByLabelText('수업 정보를 불러오는 중')).toHaveAttribute('aria-busy', 'true')
    expect(screen.queryByRole('button', { name: '라이브 방 입장' })).not.toBeInTheDocument()
  })

  it('centers the empty student state on joining the first course', async () => {
    vi.mocked(getMyCourses).mockResolvedValue([])
    vi.mocked(getActiveLiveSession).mockResolvedValue(null)
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)

    expect(await screen.findByText('첫 수업에 참여해 보세요')).toBeInTheDocument()
    expect(screen.getByLabelText('참여 코드 6자리')).toBeInTheDocument()
  })

  it('does not duplicate a course after a successful join response', async () => {
    const user = userEvent.setup()
    vi.mocked(joinCourse).mockResolvedValue(courses[1])
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)

    const input = await screen.findByLabelText('참여 코드 6자리')
    await user.type(input, courses[1].joinCode)
    await user.click(screen.getByRole('button', { name: '참여하기' }))

    expect(await screen.findByRole('status')).toHaveTextContent('운영체제')
    expect(screen.getAllByText('운영체제')).toHaveLength(1)
  })

  it('explains that live entry is not connected without navigating', async () => {
    const user = userEvent.setup()
    render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)
    const beforeHash = window.location.hash

    await user.click(await screen.findByRole('button', { name: '라이브 방 입장' }))

    expect(await screen.findByRole('status')).toHaveTextContent('백엔드 라이브 방이 아직 연결되지 않았습니다.')
    expect(window.location.hash).toBe(beforeHash)
  })
})
