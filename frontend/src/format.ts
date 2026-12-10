import type { Language, QuestionType, SessionStatus, VideoStatus } from './types'

const pad = (value: number) => String(value).padStart(2, '0')

/** 초 → "m:ss" 또는 "h:mm:ss" */
export function formatClock(totalSec: number): string {
  const sec = Math.max(0, Math.floor(totalSec))
  const hours = Math.floor(sec / 3600)
  const minutes = Math.floor((sec % 3600) / 60)
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(sec % 60)}` : `${minutes}:${pad(sec % 60)}`
}

/** "3:25", "1:02:05", "205" → 초. 비어 있으면 undefined, 형식이 틀리면 null */
export function parseClock(text: string): number | null | undefined {
  const value = text.trim()
  if (value === '') return undefined
  if (!/^\d+(:\d{1,2}){0,2}$/.test(value)) return null
  const parts = value.split(':').map(Number)
  if (parts.slice(1).some((part) => part >= 60)) return null
  return parts.reduce((total, part) => total * 60 + part, 0)
}

export const SESSION_STATUS_LABEL: Record<SessionStatus, string> = {
  WAITING: '시작 전', PLAYING: '진행 중', QUIZ_OPEN: '문제 풀이 중', QUIZ_CLOSED: '문제 마감', ENDED: '종료',
}

export const VIDEO_STATUS_LABEL: Record<VideoStatus, string> = {
  PENDING: '대기', TRANSCODING: '변환 중', READY: '준비됨', FAILED: '실패',
}

export const LANGUAGE_LABEL: Record<Language, string> = { PYTHON: 'Python', C: 'C', JAVA: 'Java' }

const VERDICT_LABEL: Record<string, string> = {
  ACCEPTED: '정답', WRONG_ANSWER: '오답', COMPILE_ERROR: '컴파일 오류', RUNTIME_ERROR: '실행 오류',
  TIME_LIMIT_EXCEEDED: '시간 초과', MEMORY_LIMIT_EXCEEDED: '메모리 초과',
}
export const verdictLabel = (verdict: string | null | undefined) => verdict ? VERDICT_LABEL[verdict] ?? verdict : '채점 중'

const JUDGE_STATUS_LABEL: Record<string, string> = { PENDING: '채점 대기', RUNNING: '채점 중', DONE: '채점 완료' }
export const judgeStatusLabel = (status: string) => JUDGE_STATUS_LABEL[status] ?? status

export const TYPE_LABEL: Record<QuestionType, string> = { MCQ: '객관식', CODE: '코드', DRAWING: '그림' }
export const messageOf = (error: unknown) => (error as { message?: string })?.message ?? '요청에 실패했습니다.'
export const isNumber = (value: unknown): value is number => typeof value === 'number' && Number.isFinite(value)

/** 영상 수강(VOD) 방의 상태 라벨 */
export const VOD_STATUS_LABEL: Record<SessionStatus, string> = {
  WAITING: '시작 전', PLAYING: '수강 가능', QUIZ_OPEN: '수강 가능', QUIZ_CLOSED: '수강 가능', ENDED: '수강 종료',
}

const shortDateTime = (value: string | number) => new Date(value).toLocaleString('ko-KR', { month: 'numeric', day: 'numeric', hour: 'numeric', minute: '2-digit' })
export const formatDeadline = (value: string | number) => shortDateTime(value)
/** "12. 10. 오후 9:13 ~ 12. 17. 오후 9:13" */
export const formatPeriod = (from: string | null, until: string | null) =>
  `${from ? shortDateTime(from) : '바로 시작'} ~ ${until ? shortDateTime(until) : '제한 없음'}`

/** 남은 시간을 "3일 4시간", "2시간 10분", "5분" 형태로 */
export function formatRemaining(ms: number): string {
  const minutes = Math.max(0, Math.floor(ms / 60000))
  const days = Math.floor(minutes / 1440)
  const hours = Math.floor((minutes % 1440) / 60)
  if (days > 0) return `${days}일 ${hours}시간`
  if (hours > 0) return `${hours}시간 ${minutes % 60}분`
  return `${Math.max(1, minutes)}분`
}
