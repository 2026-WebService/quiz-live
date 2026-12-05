import { describe, expect, it } from 'vitest'
import { createCourse, getCourse, getCourseMembers, selectActiveLiveSession } from './mockApi'
import type { LiveSessionSummary, User } from '../types'

const student: User = { userId: 2, name: '이학생', role: 'STUDENT' }
const professor: User = { userId: 1, name: '김교수', role: 'PROFESSOR' }
const sessions: LiveSessionSummary[] = [
  {
    liveSessionId: 11,
    courseId: 1,
    startsAt: '2026-12-03T04:00:00Z',
    endsAt: '2026-12-03T05:15:00Z',
    status: 'LIVE',
  },
]

describe('selectActiveLiveSession', () => {
  it('returns the live session for a course the student joined', () => {
    expect(selectActiveLiveSession(student, [1], sessions)).toEqual(sessions[0])
  })

  it('does not expose a live session for a course the student did not join', () => {
    expect(selectActiveLiveSession(student, [3], sessions)).toBeNull()
  })

  it('returns null for a professor account', () => {
    expect(selectActiveLiveSession(professor, [1], sessions)).toBeNull()
  })
})

describe('course reads', () => {
  it('returns detail to a member and rejects an outsider', async () => {
    await expect(getCourse(student, 1)).resolves.toMatchObject({ courseId: 1, title: '웹서비스개발' })
    await expect(getCourse(student, 2)).rejects.toMatchObject({ code: 'FORBIDDEN' })
    await expect(getCourse(student, 999999)).rejects.toMatchObject({ code: 'NOT_FOUND' })
  })

  it('returns participating students only to the course professor', async () => {
    await expect(getCourseMembers(professor, 1)).resolves.toEqual([
      expect.objectContaining({ studentId: 2, name: '이학생', joinedAt: expect.any(String) }),
    ])
    await expect(getCourseMembers(student, 1)).rejects.toMatchObject({ code: 'FORBIDDEN' })
  })

  it('opens a newly created course from the mock store', async () => {
    const created = await createCourse(professor, '새 수업', '')
    await expect(getCourse(professor, created.courseId)).resolves.toMatchObject({ title: '새 수업' })
    await expect(getCourseMembers(professor, created.courseId)).resolves.toEqual([])
  })
})
