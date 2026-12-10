import type { Language, SessionStatus, VideoStatus } from './types'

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
