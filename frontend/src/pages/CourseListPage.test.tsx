import { render, screen } from '@testing-library/react'
import { beforeEach, expect, it, vi } from 'vitest'
import { getActiveLiveSession, getMyCourses } from '../api/api'
import CourseListPage from './CourseListPage'
import type { CourseResponse, User } from '../types'

vi.mock('../api/api', () => ({
  getMyCourses: vi.fn(), getActiveLiveSession: vi.fn(), getLiveSession: vi.fn(),
  createCourse: vi.fn(), joinCourse: vi.fn(),
}))
const student = { userId: 2, email: 'student@example.com', name: '학생', profileImageUrl: null, role: 'STUDENT' } as User
const course = { courseId: 3, title: '실제 수업', professorName: '교수', activeSessionId: null, joinCode: 'ABC123' } as CourseResponse

beforeEach(() => {
  vi.mocked(getMyCourses).mockReset().mockResolvedValue([course])
  vi.mocked(getActiveLiveSession).mockReset().mockResolvedValue(null)
})

it('shows backend courses and requests a live session using those courses', async () => {
  render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)
  expect(await screen.findByText('실제 수업')).toBeInTheDocument()
  expect(getActiveLiveSession).toHaveBeenCalledWith([course])
  expect(screen.getByText('현재 진행 중인 라이브 수업이 없습니다')).toBeInTheDocument()
})

it('shows an error and retry action when the course API fails', async () => {
  vi.mocked(getMyCourses).mockRejectedValue({ message: '서버 오류' })
  render(<CourseListPage user={student} onOpenCourse={vi.fn()} />)
  expect(await screen.findByRole('alert')).toHaveTextContent('서버 오류')
  expect(screen.getByRole('button', { name: '다시 시도' })).toBeInTheDocument()
})
