import { useEffect, useRef, useState } from 'react'
import { endLiveSession, getQuestions, getReplay } from '../api/api'
import HlsPlayer from '../components/HlsPlayer'
import QuizAnswerForm from '../components/QuizAnswerForm'
import QuizResultsPanel from '../components/QuizResultsPanel'
import { formatClock, formatDeadline, formatRemaining, isNumber, LANGUAGE_LABEL, messageOf, TYPE_LABEL, VOD_STATUS_LABEL } from '../format'
import type { CourseResponse, QuestionResponse, Replay, ReplayQuiz, User } from '../types'

interface Props { course: CourseResponse; sessionId: number; user: User; onBack: () => void; onReplay: () => void }

// 재생 위치가 이만큼(초) 넘게 한 번에 뛰면 건너뛰기(드래그)로 보고 문제를 자동으로 띄우지 않는다
const MAX_NATURAL_STEP_SEC = 1.5

/**
 * 영상 수강 (정해진 기간 동안 학생이 각자 보는 영상)
 * - 학생: 영상을 자유롭게 보다가 문제의 출제 위치에 닿으면 영상이 멈추고 문제가 자동으로 나온다
 * - 교수: 영상을 미리 보고, 문제별 제출 현황·집계를 보고 그림 문제를 채점한다
 */
export default function VodPage({ course, sessionId, user, onBack, onReplay }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [replay, setReplay] = useState<Replay | null>(null)
  const [questions, setQuestions] = useState<Record<number, QuestionResponse>>({})
  const [error, setError] = useState<string | null>(null)
  const [now, setNow] = useState(() => Date.now())
  const [activeId, setActiveId] = useState<number | null>(null)
  const [selectedId, setSelectedId] = useState<number | null>(null)
  const [answered, setAnswered] = useState<Set<number>>(new Set())
  const [command, setCommand] = useState<{ action: 'PLAY' | 'PAUSE'; key: number } | undefined>()
  const [seekTo, setSeekTo] = useState<{ positionSec: number; key: number } | undefined>()
  const [ending, setEnding] = useState(false)

  const lastPosition = useRef(-1)
  const activeRef = useRef<number | null>(null)
  const shown = useRef(new Set<number>())
  const keyCounter = useRef(0)
  const cardRef = useRef<HTMLElement>(null)

  useEffect(() => {
    let alive = true
    getReplay(sessionId)
      .then((loaded) => { if (alive) setReplay(loaded) })
      .catch((reason) => { if (alive) setError(messageOf(reason)) })
    return () => { alive = false }
  }, [sessionId])

  useEffect(() => {
    if (!isProfessor || !replay) return
    let alive = true
    getQuestions(replay.videoId)
      .then((list) => { if (alive) setQuestions(Object.fromEntries(list.map((item) => [item.questionId, item]))) })
      .catch(() => {})
    return () => { alive = false }
  }, [isProfessor, replay])

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 10_000)
    return () => window.clearInterval(timer)
  }, [])

  const nextKey = () => ++keyCounter.current

  function openQuiz(quiz: ReplayQuiz, seek: boolean) {
    activeRef.current = quiz.liveQuizId
    shown.current.add(quiz.liveQuizId)
    setActiveId(quiz.liveQuizId)
    setCommand({ action: 'PAUSE', key: nextKey() })
    if (seek) { setSeekTo({ positionSec: quiz.positionSec, key: nextKey() }); lastPosition.current = quiz.positionSec }
    window.setTimeout(() => cardRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest' }), 0)
  }

  function closeQuiz() {
    activeRef.current = null
    setActiveId(null)
    setCommand({ action: 'PLAY', key: nextKey() })
  }

  function handleTimeUpdate(position: number) {
    const last = lastPosition.current
    lastPosition.current = position
    if (isProfessor || !replay || activeRef.current !== null) return
    if (position < last || position - last > MAX_NATURAL_STEP_SEC) return
    const due = replay.quizzes.find((quiz) => !shown.current.has(quiz.liveQuizId) && !quiz.mySubmissionId && !answered.has(quiz.liveQuizId)
      && quiz.positionSec > last && quiz.positionSec <= position)
    if (due) openQuiz(due, false)
  }

  async function endNow() {
    if (ending || !window.confirm('영상 수강을 지금 종료할까요? 종료하면 학생이 더 이상 제출할 수 없습니다.')) return
    setEnding(true); setError(null)
    try { await endLiveSession(sessionId); setReplay(await getReplay(sessionId)) } catch (reason) { setError(messageOf(reason)) }
    finally { setEnding(false) }
  }

  if (!replay) return <div className="page"><button className="link" onClick={onBack}>← 수업 상세</button>
    {error ? <p className="notice error" role="alert">{error}</p> : <p role="status">영상 수강을 불러오는 중입니다.</p>}</div>

  const until = replay.availableUntil ? Date.parse(replay.availableUntil) : null
  const ended = replay.status === 'ENDED' || (until !== null && now >= until)
  const status = ended ? 'ENDED' : replay.status ?? 'PLAYING'
  const active = replay.quizzes.find((quiz) => quiz.liveQuizId === activeId) ?? null
  const selected = replay.quizzes.find((quiz) => quiz.liveQuizId === selectedId) ?? null
  const selectedQuestion = selected ? questions[selected.question.questionId] : undefined
  const done = (quiz: ReplayQuiz) => Boolean(quiz.mySubmissionId) || answered.has(quiz.liveQuizId)

  return <div className="page vod-page">
    <div className="page-head live-head">
      <div>
        <button className="link" onClick={onBack}>← 수업 상세</button>
        <h1>{course.title} · 영상 수강</h1>
        <p className="muted">{replay.videoTitle}</p>
      </div>
      <span className={`session-status status-${status.toLowerCase()}`}>{VOD_STATUS_LABEL[status]}</span>
    </div>
    {error && <p className="notice error" role="alert">{error}</p>}

    {ended
      ? <div className="notice ok ended-banner">{isProfessor ? '수강 기간이 끝났습니다.' : '수강 기간이 끝났습니다. 다시보기에서 영상과 문제를 다시 풀어볼 수 있습니다.'}
        {!isProfessor && <button className="primary small" onClick={onReplay}>다시보기</button>}</div>
      : until !== null && <p className="muted vod-period">수강 마감 {formatDeadline(until)} · <b>남은 기간 {formatRemaining(until - now)}</b></p>}

    <section className="panel live-stage">
      <HlsPlayer source={replay.hlsUrl} playback={null} controls seekTo={seekTo} command={command} onTimeUpdate={handleTimeUpdate} />
      {isProfessor && !ended && <div className="live-controls">
        <button className="danger end-session" disabled={ending} onClick={() => void endNow()}>{ending ? '종료하는 중…' : '수강 지금 종료'}</button>
      </div>}
    </section>

    {!isProfessor && active && <section className="panel current-quiz" ref={cardRef} aria-label="퀴즈">
      <div className="quiz-head">
        <span className={`badge type-${active.question.type.toLowerCase()}`}>{TYPE_LABEL[active.question.type]}</span>
        <h2>{active.question.title}</h2>
        <span className="countdown done">{formatClock(active.positionSec)} 지점 문제</span>
      </div>
      <p className="quiz-content">{active.question.content}</p>
      <QuizAnswerForm key={active.liveQuizId} liveQuizId={active.liveQuizId} question={active.question}
        mySubmissionId={active.mySubmissionId} disabled={ended}
        onSubmitted={() => setAnswered((previous) => new Set(previous).add(active.liveQuizId))} />
      <div className="form-actions"><button onClick={closeQuiz}>닫고 이어서 보기</button></div>
    </section>}

    <section className="panel vod-quizzes">
      <h2>수강 문제 {replay.quizzes.length}개</h2>
      {replay.quizzes.length === 0 && <p className="muted">이 영상에는 출제 위치가 정해진 문제가 없습니다.</p>}
      <ul>
        {replay.quizzes.map((quiz) => <li key={quiz.liveQuizId} className={`vod-quiz ${quiz.liveQuizId === (isProfessor ? selectedId : activeId) ? 'current' : ''}`}>
          <button className="link time-chip" onClick={() => setSeekTo({ positionSec: quiz.positionSec, key: nextKey() })}>▶ {formatClock(quiz.positionSec)}</button>
          <span className={`badge type-${quiz.question.type.toLowerCase()}`}>{TYPE_LABEL[quiz.question.type]}</span>
          <strong className="ellipsis" title={quiz.question.title}>{quiz.question.title}</strong>
          {!isProfessor && <span className={`result-tag ${done(quiz) ? 'ok' : ''}`}>{done(quiz) ? '제출 완료' : '미제출'}</span>}
          {isProfessor
            ? <button onClick={() => setSelectedId(quiz.liveQuizId === selectedId ? null : quiz.liveQuizId)}>{quiz.liveQuizId === selectedId ? '닫기' : '결과 보기'}</button>
            : <button disabled={ended} onClick={() => openQuiz(quiz, true)}>{done(quiz) ? '다시 풀기' : '풀기'}</button>}
        </li>)}
      </ul>
    </section>

    {isProfessor && selected && <>
      <section className="panel current-quiz">
        <div className="quiz-head">
          <span className={`badge type-${selected.question.type.toLowerCase()}`}>{TYPE_LABEL[selected.question.type]}</span>
          <h2>{selected.question.title}</h2>
        </div>
        <p className="quiz-content">{selected.question.content}</p>
        {selected.question.type === 'CODE' && <p className="muted">언어: {selected.question.languages?.map((item) => LANGUAGE_LABEL[item]).join(', ')}</p>}
        {selected.question.type === 'DRAWING' && isNumber(selected.question.maxScore) && <p className="muted">배점 {selected.question.maxScore}점 · 교수 직접 채점</p>}
      </section>
      <QuizResultsPanel key={selected.liveQuizId} liveQuizId={selected.liveQuizId} maxScore={selected.question.maxScore}
        choices={selected.question.type === 'MCQ' ? selected.question.choices : undefined} answerIndex={selectedQuestion?.answerIndex} />
    </>}
  </div>
}
