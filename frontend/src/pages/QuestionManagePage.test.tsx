import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, it, vi } from 'vitest'
import { createQuestion, getQuestions, getVideos } from '../api/api'
import QuestionManagePage from './QuestionManagePage'
import type { CourseResponse } from '../types'

vi.mock('../api/api', () => ({ getVideos: vi.fn(), getQuestions: vi.fn(), createQuestion: vi.fn(), deleteQuestion: vi.fn() }))
const course = { courseId: 2, title: '수업' } as CourseResponse

beforeEach(() => {
  vi.mocked(getVideos).mockResolvedValue([{ videoId: 4, title: '영상', status: 'READY', durationSec: 120, createdAt: '2026-12-01T00:00:00Z' }])
  vi.mocked(getQuestions).mockResolvedValue([])
  vi.mocked(createQuestion).mockResolvedValue({ questionId: 7, videoId: 4, type: 'CODE', title: '합', content: '합 출력', timeLimitSec: 60, createdAt: '2026-12-01T00:00:00Z' })
})

it('submits the code test case entered by the professor', async () => {
  const user = userEvent.setup()
  render(<QuestionManagePage course={course} onBack={vi.fn()} />)
  await screen.findByText('영상')
  await user.selectOptions(screen.getByLabelText('유형'), 'CODE')
  await user.type(screen.getByLabelText('제목'), '합')
  await user.type(screen.getByLabelText('내용'), '합 출력')
  await user.clear(screen.getByLabelText('테스트 입력 1'))
  await user.type(screen.getByLabelText('테스트 입력 1'), '9 4')
  await user.clear(screen.getByLabelText('기대 출력 1'))
  await user.type(screen.getByLabelText('기대 출력 1'), '13')
  await user.click(screen.getByRole('button', { name: '등록' }))

  expect(createQuestion).toHaveBeenCalledWith(4, expect.objectContaining({
    type: 'CODE', testCases: [{ input: '9 4', expectedOutput: '13', sample: true }],
  }))
})
