export type Role = 'STUDENT' | 'PROFESSOR'
export type QuestionType = 'MCQ' | 'CODE' | 'DRAWING'
export type Language = 'PYTHON' | 'C' | 'JAVA'
export type VideoStatus = 'PENDING' | 'TRANSCODING' | 'READY' | 'FAILED'
export type SessionMode = 'LIVE' | 'VOD'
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
export interface VideoStatusResponse { videoId: number; status: VideoStatus; progress: number; failureReason: string | null }
export interface VideoResponse extends VideoSummary { courseId: number; description: string | null; hlsUrl: string | null; failureReason: string | null; renditions: unknown[] }

export interface LiveSessionSummary {
  sessionId: number
  courseId: number
  videoId: number
  videoTitle: string
  mode?: SessionMode
  status: SessionStatus
  createdAt: string
  scheduledStartAt: string | null
  startedAt: string | null
  endedAt: string | null
  availableUntil?: string | null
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
  currentQuiz: { liveQuizId: number; question: StudentQuestion | QuestionResponse; deadlineAt: string; mySubmissionId: number | null } | null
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

export interface StudentQuestion {
  questionId: number; type: QuestionType; title: string; content: string; timeLimitSec: number
  choices?: string[]; languages?: Language[]; sampleTestCases?: TestCase[]; totalTestCaseCount?: number; maxScore?: number
}
export interface SubmissionCreated { submissionId: number; status: 'PENDING' | 'RUNNING' | 'DONE'; correct?: boolean; submittedAt: string }
export interface JudgeResult { verdict: string; compileMessage: string | null; passedCount: number; totalCount: number; testCaseResults: { index: number; sample: boolean; verdict: string; timeMs: number | null; actualOutput: string | null }[] }
export interface SubmissionResult { submissionId: number; status: 'PENDING' | 'RUNNING' | 'DONE'; result: JudgeResult | null }
export interface SubmissionDetail {
  submissionId: number; liveQuizId: number; studentId: number; studentName: string; type: QuestionType
  status: string; submittedAt: string
  code?: { language: Language; sourceCode: string; verdict: string | null; compileMessage: string | null; passedCount: number | null; totalCount: number | null; testCaseResults: JudgeResult['testCaseResults'] | null }
  mcq?: { choiceIndex: number; correct: boolean }
  drawing?: { imageUrl: string; score: number | null; comment: string | null; reviewedAt: string | null }
}
export interface SubmissionSummary { submissionId: number; studentId: number; studentName: string; submittedAt: string; status: string; correct?: boolean; verdict?: string; score?: number }
export interface QuizResults { liveQuizId: number; type: QuestionType; closed: boolean; submittedCount: number; correctCount?: number; correctRate?: number; choiceCounts?: number[]; verdictCounts?: Record<string, number>; reviewedCount?: number; averageScore?: number }
export interface ChatMessage { messageId: number; sessionId: number; senderId: number; senderName: string; senderRole: Role; content: string; sentAt: string }
export interface ChatMessages { messages: ChatMessage[]; hasNext: boolean }
export interface ReplayQuiz { liveQuizId: number; positionSec: number; question: StudentQuestion; mySubmissionId?: number | null }
export interface Replay {
  sessionId: number; videoId: number; videoTitle: string; hlsUrl: string
  mode?: SessionMode; status?: SessionStatus; availableUntil?: string | null; endedAt: string | null
  quizzes: ReplayQuiz[]
}

export interface ApiError { httpStatus: string; code: string; message: string }
