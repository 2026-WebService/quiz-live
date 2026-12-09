export type Role = 'STUDENT' | 'PROFESSOR'
export type QuestionType = 'MCQ' | 'CODE' | 'DRAWING'
export type Language = 'PYTHON' | 'C' | 'JAVA'
export type VideoStatus = 'PENDING' | 'TRANSCODING' | 'READY' | 'FAILED'
export type SessionStatus = 'WAITING' | 'PLAYING' | 'QUIZ_OPEN' | 'QUIZ_CLOSED' | 'ENDED'

export interface User {
  userId: number
  email: string
  name: string | null
  profileImageUrl: string | null
  role: Role | 'NOT_REGISTERED' | 'ADMIN'
}

export interface CourseResponse {
  courseId: number
  title: string
  description: string | null
  professorId: number
  professorName: string | null
  joinCode: string
  activeSessionId: number | null
  createdAt: string
}

export interface CourseMemberResponse {
  studentId: number
  name: string
  joinedAt: string
}

export interface VideoSummary {
  videoId: number
  title: string
  status: VideoStatus
  durationSec: number | null
  createdAt: string
}

export interface LiveSessionSummary {
  sessionId: number
  courseId: number
  videoId: number
  videoTitle: string
  status: SessionStatus
  createdAt: string
  scheduledStartAt: string | null
  startedAt: string | null
  endedAt: string | null
}

export interface Playback { playing: boolean; positionSec: number; positionUpdatedAt: string | null }
export interface LiveSessionSnapshot {
  sessionId: number
  courseId: number
  videoId: number
  hlsUrl: string | null
  status: SessionStatus
  scheduledStartAt: string | null
  playback: Playback | null
  currentQuiz: { liveQuizId: number; question: unknown; deadlineAt: string; mySubmissionId: number | null } | null
  serverTime: string
}

export interface TestCase { input: string; expectedOutput: string; sample: boolean }
export interface QuestionResponse {
  questionId: number
  videoId: number
  type: QuestionType
  title: string
  content: string
  timeLimitSec: number
  triggerSec?: number
  choices?: string[]
  answerIndex?: number
  languages?: Language[]
  testCases?: TestCase[]
  maxScore?: number
  createdAt: string
}
export type QuestionCreateRequest = Omit<QuestionResponse, 'questionId' | 'videoId' | 'createdAt'>

export interface ApiError { httpStatus: string; code: string; message: string }
