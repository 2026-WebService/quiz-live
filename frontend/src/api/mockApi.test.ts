import { describe, expect, it } from 'vitest'
import { selectActiveLiveSession } from './mockApi'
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
