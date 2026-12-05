import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import App from './App'

it('opens course detail and its participating students from the professor list', async () => {
  window.location.hash = '#/courses'
  const user = userEvent.setup()
  render(<App />)

  await user.click((await screen.findAllByRole('button', { name: '수업 상세' }))[0])

  expect(await screen.findByRole('heading', { name: '웹서비스개발' })).toBeInTheDocument()
  expect(await screen.findByText('이학생')).toBeInTheDocument()
})

it('opens a newly created course and its empty member list', async () => {
  window.location.hash = '#/courses'
  const user = userEvent.setup()
  render(<App />)

  await user.type(await screen.findByRole('textbox', { name: '수업 이름' }), '새로 개설한 수업')
  await user.click(screen.getByRole('button', { name: '만들기' }))
  const title = await screen.findByRole('heading', { name: '새로 개설한 수업' })
  await user.click(title.closest('article')!.querySelector('button')!)

  expect(await screen.findByRole('heading', { name: '새로 개설한 수업' })).toBeInTheDocument()
  expect(await screen.findByText(/아직 참여한 학생이 없습니다/)).toBeInTheDocument()
})

it('lets a student open the current live course detail', async () => {
  window.location.hash = '#/courses'
  const user = userEvent.setup()
  render(<App />)
  await user.click(screen.getByRole('button', { name: '학생' }))

  await user.click(await screen.findByRole('button', { name: '진행 중인 수업 상세' }))

  expect(await screen.findByRole('heading', { name: '웹서비스개발' })).toBeInTheDocument()
  expect(screen.queryByText('참여 학생 1명')).not.toBeInTheDocument()
})
