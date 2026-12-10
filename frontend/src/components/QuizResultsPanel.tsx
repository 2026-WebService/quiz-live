import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getQuizResults, getSubmission, getSubmissions, reviewDrawing } from '../api/api'
import { requestBlob } from '../api/client'
import { isNumber, judgeStatusLabel, messageOf, verdictLabel } from '../format'
import type { QuestionType, QuizResults, SubmissionDetail, SubmissionSummary } from '../types'

interface Props {
  liveQuizId: number
  /** 그림 문제의 배점 */
  maxScore?: number
  /** 있으면 객관식 보기별 선택 수를 막대로 보여준다 */
  choices?: string[]
  answerIndex?: number
}

function submissionResultText(item: SubmissionSummary, type: QuestionType | undefined) {
  if (type === 'MCQ' || item.correct != null) return item.correct ? '정답' : '오답'
  if (type === 'DRAWING') return isNumber(item.score) ? `${item.score}점` : '채점 대기'
  return item.verdict ? verdictLabel(item.verdict) : judgeStatusLabel(item.status)
}

/** 교수가 퀴즈 하나의 제출 현황·집계를 보고 그림 문제를 채점하는 패널 (3초마다 갱신) */
export default function QuizResultsPanel({ liveQuizId, maxScore, choices, answerIndex }: Props) {
  const [stats, setStats] = useState<QuizResults | null>(null)
  const [submissions, setSubmissions] = useState<SubmissionSummary[]>([])
  const [reviewing, setReviewing] = useState<SubmissionDetail | null>(null)
  const [drawingUrl, setDrawingUrl] = useState<string | null>(null)
  const [score, setScore] = useState(0)
  const [comment, setComment] = useState('')
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const load = () => {
      void getQuizResults(liveQuizId).then(setStats).catch(() => {})
      void getSubmissions(liveQuizId).then(setSubmissions).catch(() => {})
    }
    load()
    const timer = window.setInterval(load, 3000)
    return () => window.clearInterval(timer)
  }, [liveQuizId])

  useEffect(() => () => { if (drawingUrl) URL.revokeObjectURL(drawingUrl) }, [drawingUrl])

  async function openReview(item: SubmissionSummary) {
    setError(null)
    try {
      const detail = await getSubmission(item.submissionId)
      setReviewing(detail); setScore(detail.drawing?.score ?? 0); setComment(detail.drawing?.comment ?? '')
      const blob = await requestBlob(`/submissions/${item.submissionId}/drawing`)
      setDrawingUrl(URL.createObjectURL(blob))
    } catch (reason) { setError(messageOf(reason)) }
  }

  async function saveReview(event: FormEvent) {
    event.preventDefault()
    if (!reviewing || saving) return
    setSaving(true); setError(null)
    try {
      await reviewDrawing(reviewing.submissionId, score, comment)
      setReviewing(null); setDrawingUrl(null)
      setSubmissions(await getSubmissions(liveQuizId))
    } catch (reason) { setError(messageOf(reason)) }
    finally { setSaving(false) }
  }

  if (!stats) return <section className="panel quiz-results"><p className="muted" role="status">결과를 불러오는 중입니다.</p></section>

  return <>
    <section className="panel quiz-results">
      <h2>문제 결과</h2>
      {error && <p className="notice error" role="alert">{error}</p>}
      <div className="stat-row">
        <div><small className="muted">제출</small><b>{stats.submittedCount}명</b></div>
        {isNumber(stats.correctRate) && <div><small className="muted">정답률</small><b>{Math.round(stats.correctRate * 100)}%</b></div>}
        {isNumber(stats.reviewedCount) && <div><small className="muted">채점 완료</small><b>{stats.reviewedCount}명</b></div>}
        {isNumber(stats.averageScore) && <div><small className="muted">평균 점수</small><b>{stats.averageScore.toFixed(1)}점</b></div>}
      </div>
      {choices && stats.choiceCounts && <ol className="choice-stats">
        {choices.map((item, index) => {
          const count = stats.choiceCounts?.[index] ?? 0
          const ratio = stats.submittedCount ? count / stats.submittedCount : 0
          const answer = answerIndex === index
          return <li key={index} className={answer ? 'answer' : ''}>
            <span className="choice-text">{item}{answer && ' ✓'}</span>
            <span className="bar"><span style={{ width: `${ratio * 100}%` }} /></span>
            <span className="count">{count}명</span>
          </li>
        })}
      </ol>}
      {stats.verdictCounts && Object.keys(stats.verdictCounts).length > 0 && <p className="muted">
        {Object.entries(stats.verdictCounts).map(([verdict, count]) => `${verdictLabel(verdict)} ${count}명`).join(' · ')}
      </p>}
      {submissions.length === 0 ? <p className="muted">아직 제출한 학생이 없습니다.</p> : <ul className="submission-list">
        {submissions.map((item) => <li key={item.submissionId}>
          <strong>{item.studentName}</strong>
          <span className="muted">{new Date(item.submittedAt).toLocaleString('ko-KR', { month: 'numeric', day: 'numeric', hour: 'numeric', minute: '2-digit' })}</span>
          <span className={`result-tag ${item.correct === true || item.verdict === 'ACCEPTED' ? 'ok' : item.correct === false || (item.verdict && item.verdict !== 'ACCEPTED') ? 'bad' : ''}`}>{submissionResultText(item, stats.type)}</span>
          {stats.type === 'DRAWING' && <button className="small" onClick={() => void openReview(item)}>그림 채점</button>}
        </li>)}
      </ul>}
    </section>

    {reviewing && <form className="panel review-form" onSubmit={saveReview}>
      <h2>{reviewing.studentName} 그림 채점</h2>
      {drawingUrl ? <img className="drawing-preview" src={drawingUrl} alt="제출한 그림" /> : <p className="muted">그림을 불러오는 중…</p>}
      <label>점수{isNumber(maxScore) && ` (최대 ${maxScore}점)`}<input type="number" min={0} max={maxScore} value={score} onChange={(event) => setScore(Number(event.target.value))} /></label>
      <label>코멘트<textarea value={comment} onChange={(event) => setComment(event.target.value)} /></label>
      <div className="form-actions">
        <button type="button" onClick={() => { setReviewing(null); setDrawingUrl(null) }}>닫기</button>
        <button className="primary" disabled={saving}>저장</button>
      </div>
    </form>}
  </>
}
