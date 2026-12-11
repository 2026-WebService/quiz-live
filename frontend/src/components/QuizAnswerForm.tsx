import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { getSubmissionResult, submitChoice, submitCode, submitDrawing } from '../api/api'
import { isNumber, judgeStatusLabel, LANGUAGE_LABEL, messageOf, verdictLabel } from '../format'
import type { Language, StudentQuestion, SubmissionCreated } from '../types'
import DrawingPad from './DrawingPad'

interface Props {
  liveQuizId: number
  question: StudentQuestion
  /** 이미 낸 제출이 있으면 그 ID (코드 채점 결과를 이어서 보여준다) */
  mySubmissionId?: number | null
  /** 마감됐거나 수강 기간이 끝나서 더 제출할 수 없을 때 */
  disabled?: boolean
  onSubmitted?: (created: SubmissionCreated) => void
}

/** 학생이 객관식·코드·그림 문제에 답하는 폼 (라이브 퀴즈와 영상 수강에서 함께 쓴다) */
export default function QuizAnswerForm({ liveQuizId, question, mySubmissionId, disabled = false, onSubmitted }: Props) {
  const [choice, setChoice] = useState<number | null>(null)
  const [language, setLanguage] = useState<Language>(question.languages?.[0] ?? 'PYTHON')
  const [sourceCode, setSourceCode] = useState('')
  const [drawing, setDrawing] = useState<File | null>(null)
  const [drawingMode, setDrawingMode] = useState<'pad' | 'file'>('pad')
  const [codeSubmissionId, setCodeSubmissionId] = useState<number | null>(question.type === 'CODE' ? mySubmissionId ?? null : null)
  const [submitted, setSubmitted] = useState(Boolean(mySubmissionId))
  const [result, setResult] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  useEffect(() => {
    if (!codeSubmissionId) return
    let active = true
    let done = false
    const check = () => getSubmissionResult(codeSubmissionId).then((response) => {
      if (!active) return
      if (response.status === 'DONE' && response.result) {
        done = true
        setResult(`${verdictLabel(response.result.verdict)} · ${response.result.passedCount}/${response.result.totalCount} 통과`)
      } else setResult(`제출 완료 · ${judgeStatusLabel(response.status)}`)
    }).catch(() => {})
    void check()
    const timer = window.setInterval(() => { if (!done) void check() }, 1000)
    return () => { active = false; window.clearInterval(timer) }
  }, [codeSubmissionId])

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (pending || disabled) return
    setPending(true); setError(null)
    try {
      if (question.type === 'DRAWING' && drawing && (drawing.type !== 'image/png' || drawing.size > 5 * 1024 * 1024)) throw new Error('5 MB 이하 PNG 파일을 선택해 주세요.')
      const created = question.type === 'MCQ' && choice !== null ? await submitChoice(liveQuizId, choice)
        : question.type === 'CODE' && sourceCode.trim() ? await submitCode(liveQuizId, language, sourceCode)
          : question.type === 'DRAWING' && drawing ? await submitDrawing(liveQuizId, drawing)
            : null
      if (!created) throw new Error(question.type === 'MCQ' ? '보기를 선택해 주세요.' : question.type === 'CODE' ? '코드를 입력해 주세요.' : '그림을 그리거나 PNG 파일을 선택해 주세요.')
      setSubmitted(true)
      if (question.type === 'CODE') { setCodeSubmissionId(created.submissionId); setResult('제출 완료 · 채점 대기') }
      else setResult(created.correct == null ? '제출 완료' : created.correct ? '제출 완료 · 정답' : '제출 완료 · 오답')
      onSubmitted?.(created)
    } catch (reason) { setError(messageOf(reason)) }
    finally { setPending(false) }
  }

  return <form className="answer-form" onSubmit={submit}>
    {question.type === 'MCQ' && <div className="answer-choices">
      {question.choices?.map((item, index) => <label key={index} className={`answer-choice ${choice === index ? 'selected' : ''}`}>
        <input type="radio" name={`quiz-choice-${liveQuizId}`} checked={choice === index} disabled={disabled} onChange={() => setChoice(index)} />{item}
      </label>)}
    </div>}
    {question.type === 'CODE' && <>
      {question.sampleTestCases?.length ? <div className="samples">
        {question.sampleTestCases.map((sample, index) => <div key={index} className="sample">
          <div><small className="muted">예제 입력 {index + 1}</small><pre>{sample.input || '(없음)'}</pre></div>
          <div><small className="muted">예제 출력 {index + 1}</small><pre>{sample.expectedOutput}</pre></div>
        </div>)}
        {isNumber(question.totalTestCaseCount) && <small className="muted">채점 테스트 케이스 {question.totalTestCaseCount}개</small>}
      </div> : null}
      <label className="inline-label">언어
        <select value={language} disabled={disabled} onChange={(event) => setLanguage(event.target.value as Language)}>
          {question.languages?.map((item) => <option key={item} value={item}>{LANGUAGE_LABEL[item]}</option>)}
        </select>
      </label>
      <textarea className="code-input-area" rows={12} aria-label="소스 코드" spellCheck={false} value={sourceCode} disabled={disabled} onChange={(event) => setSourceCode(event.target.value)} />
    </>}
    {question.type === 'DRAWING' && <>
      <div className="segmented">
        <button type="button" className={drawingMode === 'pad' ? 'active' : ''} onClick={() => { setDrawingMode('pad'); setDrawing(null) }}>직접 그리기</button>
        <button type="button" className={drawingMode === 'file' ? 'active' : ''} onClick={() => { setDrawingMode('file'); setDrawing(null) }}>PNG 파일 올리기</button>
      </div>
      {drawingMode === 'pad'
        ? <DrawingPad onChange={setDrawing} />
        : <label>PNG 답안<input type="file" accept="image/png" disabled={disabled} onChange={(event) => setDrawing(event.target.files?.[0] ?? null)} /></label>}
    </>}
    {submitted && !result && <p className="muted">이미 제출했습니다. 다시 제출하면 마지막 답안으로 채점됩니다.</p>}
    {error && <p className="notice error" role="alert">{error}</p>}
    <div className="answer-actions">
      {result && <p role="status" className="submit-result">{result}</p>}
      <button className="primary" disabled={pending || disabled}>답안 제출</button>
    </div>
  </form>
}
