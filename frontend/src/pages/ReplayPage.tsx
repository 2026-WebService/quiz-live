import { useEffect, useState } from 'react'
import { getPracticeRun, getReplay, practiceChoice, practiceCode } from '../api/api'
import HlsPlayer from '../components/HlsPlayer'
import { formatClock, LANGUAGE_LABEL, verdictLabel } from '../format'
import type { ApiError, Language, Replay, User } from '../types'

interface Props { sessionId: number; user: User; onBack: () => void }
export default function ReplayPage({ sessionId, user, onBack }: Props) {
  const [replay, setReplay] = useState<Replay | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [choices, setChoices] = useState<Record<number, number>>({})
  const [codeAnswers, setCodeAnswers] = useState<Record<number, { language: Language; sourceCode: string }>>({})
  const [feedback, setFeedback] = useState<Record<number, string>>({})
  const [run, setRun] = useState<{ quizId: number; runId: string } | null>(null)
  const [seekTo, setSeekTo] = useState<{ positionSec: number; key: number } | undefined>()
  useEffect(() => { getReplay(sessionId).then(setReplay).catch((reason: ApiError) => setError(reason.message)) }, [sessionId])
  useEffect(() => {
    if (!run) return
    const timer = window.setInterval(() => {
      getPracticeRun(run.runId).then((response) => {
        if (response.status === 'DONE') {
          setFeedback((previous) => ({ ...previous, [run.quizId]: response.result ? `${verdictLabel(response.result.verdict)} · ${response.result.passedCount}/${response.result.totalCount} 통과` : '채점 완료' }))
          setRun(null)
        }
      }).catch((reason: ApiError) => { setError(reason.message); setRun(null) })
    }, 1000)
    return () => window.clearInterval(timer)
  }, [run])
  return <div className="page replay-page"><button className="link" onClick={onBack}>← 수업 상세</button><h1>다시보기</h1>
    {error && <p className="notice error" role="alert">{error}</p>}
    {!replay ? <p role="status">다시보기를 불러오는 중입니다.</p> : <>
      <h2>{replay.videoTitle}</h2><HlsPlayer source={replay.hlsUrl} playback={null} controls seekTo={seekTo} />
      <section className="panel"><h2>{replay.mode === 'VOD' ? '수강 문제' : '라이브 문제'}</h2>{replay.quizzes.length === 0 && <p>출제된 문제가 없습니다.</p>}
        {replay.quizzes.map(({ liveQuizId, positionSec, question }) => <article className="replay-quiz" key={liveQuizId}>
          <h3><button className="link" onClick={() => setSeekTo({ positionSec, key: Date.now() })}>{formatClock(positionSec)}</button> · {question.title}</h3><p>{question.content}</p>
          {user.role === 'STUDENT' && question.type === 'MCQ' && <><div className="answer-form"><div className="answer-choices">{question.choices?.map((item, index) => <label key={index} className={`answer-choice ${choices[liveQuizId] === index ? 'selected' : ''}`}><input type="radio" name={`practice-${liveQuizId}`} checked={choices[liveQuizId] === index} onChange={() => setChoices((previous) => ({ ...previous, [liveQuizId]: index }))} />{item}</label>)}</div></div>
            <button disabled={choices[liveQuizId] === undefined} onClick={() => { void practiceChoice(liveQuizId, choices[liveQuizId]).then((answer) => setFeedback((previous) => ({ ...previous, [liveQuizId]: answer.correct ? '정답' : '오답' }))).catch((reason: ApiError) => setError(reason.message)) }}>다시 풀기</button></>}
          {user.role === 'STUDENT' && question.type === 'CODE' && <><select aria-label={`${question.title} 언어`} value={codeAnswers[liveQuizId]?.language ?? question.languages?.[0] ?? 'PYTHON'} onChange={(event) => setCodeAnswers((previous) => ({ ...previous, [liveQuizId]: { language: event.target.value as Language, sourceCode: previous[liveQuizId]?.sourceCode ?? '' } }))}>{question.languages?.map((item) => <option key={item} value={item}>{LANGUAGE_LABEL[item]}</option>)}</select>
            <textarea aria-label={`${question.title} 코드`} rows={8} value={codeAnswers[liveQuizId]?.sourceCode ?? ''} onChange={(event) => setCodeAnswers((previous) => ({ ...previous, [liveQuizId]: { language: previous[liveQuizId]?.language ?? question.languages?.[0] ?? 'PYTHON', sourceCode: event.target.value } }))} />
            <button disabled={!codeAnswers[liveQuizId]?.sourceCode.trim() || Boolean(run)} onClick={() => { const answer = codeAnswers[liveQuizId]; void practiceCode(liveQuizId, answer.language, answer.sourceCode).then((created) => { setRun({ quizId: liveQuizId, runId: created.practiceRunId }); setFeedback((previous) => ({ ...previous, [liveQuizId]: '채점 중' })) }).catch((reason: ApiError) => setError(reason.message)) }}>코드 실행</button></>}
          {user.role === 'STUDENT' && question.type === 'DRAWING' && <p className="muted">그림 문제는 다시 풀기를 지원하지 않습니다.</p>}
          {feedback[liveQuizId] && <p role="status">{feedback[liveQuizId]}</p>}
        </article>)}
      </section>
    </>}
  </div>
}
