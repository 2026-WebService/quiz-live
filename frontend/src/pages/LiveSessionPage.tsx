import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { closeLiveQuiz, controlPlayback, endLiveSession, getChatMessages, getLiveSession, getMySubmission, getQuestions, openLiveQuiz, startLiveSession } from '../api/api'
import { connectLiveSocket } from '../api/liveSocket'
import HlsPlayer from '../components/HlsPlayer'
import QuizAnswerForm from '../components/QuizAnswerForm'
import QuizResultsPanel from '../components/QuizResultsPanel'
import { formatClock, isNumber, judgeStatusLabel, LANGUAGE_LABEL, messageOf, parseClock, SESSION_STATUS_LABEL, TYPE_LABEL, verdictLabel } from '../format'
import type { ChatMessage, CourseResponse, LiveSessionSnapshot, QuestionResponse, StudentQuestion, SubmissionDetail, User } from '../types'

interface Props { course: CourseResponse; sessionId: number; user: User; onBack: () => void; onReplay: () => void }
type LiveQuestion = StudentQuestion | QuestionResponse

function myResultText(mine: SubmissionDetail) {
  if (mine.type === 'MCQ') return mine.mcq?.correct ? '정답' : '오답'
  if (mine.type === 'CODE') {
    const code = mine.code
    if (!code?.verdict) return judgeStatusLabel(mine.status)
    return `${verdictLabel(code.verdict)}${isNumber(code.passedCount) ? ` · ${code.passedCount}/${code.totalCount}` : ''}`
  }
  return isNumber(mine.drawing?.score) ? `${mine.drawing.score}점` : '교수 채점 대기'
}

export default function LiveSessionPage({ course, sessionId, user, onBack, onReplay }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [snapshot, setSnapshot] = useState<LiveSessionSnapshot | null>(null)
  const [clockOffset, setClockOffset] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [questions, setQuestions] = useState<QuestionResponse[]>([])
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [chatText, setChatText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)

  // 교수 진행
  const [seekText, setSeekText] = useState('')
  const [quizToOpen, setQuizToOpen] = useState('')
  const [lastQuiz, setLastQuiz] = useState<{ liveQuizId: number; question: LiveQuestion } | null>(null)
  const [mySubmission, setMySubmission] = useState<SubmissionDetail | null>(null)

  const socket = useRef<ReturnType<typeof connectLiveSocket> | null>(null)
  const afterId = useRef<number | undefined>(undefined)
  const currentQuizId = useRef<number | null>(null)
  const chatLog = useRef<HTMLDivElement>(null)

  const refresh = useCallback(async () => {
    try {
      const next = await getLiveSession(sessionId)
      setClockOffset(Date.parse(next.serverTime) - Date.now())
      setSnapshot(next)
      if (next.currentQuiz) {
        const { liveQuizId, question } = next.currentQuiz
        if (currentQuizId.current !== liveQuizId) { currentQuizId.current = liveQuizId; setMySubmission(null) }
        setLastQuiz({ liveQuizId, question })
      }
      setError(null)
    } catch (reason) { setError(messageOf(reason)) }
  }, [sessionId])

  const refreshMessages = useCallback(async () => {
    try {
      let hasNext = true
      while (hasNext) {
        const response = await getChatMessages(sessionId, afterId.current)
        if (response.messages.length) {
          afterId.current = response.messages.at(-1)?.messageId
          setMessages((previous) => [...new Map([...previous, ...response.messages].map((item) => [item.messageId, item])).values()].sort((a, b) => a.messageId - b.messageId))
        }
        hasNext = response.hasNext && response.messages.length > 0
      }
    } catch (reason) { setError(messageOf(reason)) }
  }, [sessionId])

  useEffect(() => {
    const initial = window.setTimeout(() => { void refresh(); void refreshMessages() }, 0)
    const timer = window.setInterval(() => { void refresh(); void refreshMessages() }, 3000)
    return () => { window.clearTimeout(initial); window.clearInterval(timer) }
  }, [refresh, refreshMessages])

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 500)
    return () => window.clearInterval(timer)
  }, [])

  useEffect(() => {
    if (!isProfessor || !snapshot) return
    getQuestions(snapshot.videoId).then(setQuestions).catch((reason) => setError(messageOf(reason)))
  }, [isProfessor, snapshot?.videoId]) // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    const connection = connectLiveSocket(sessionId, () => { void refresh(); void refreshMessages() },
      (message) => { setMessages((previous) => previous.some((item) => item.messageId === message.messageId) ? previous : [...previous, message].sort((a, b) => a.messageId - b.messageId)) },
      setError)
    socket.current = connection
    return () => { connection.close(); socket.current = null }
  }, [sessionId, refresh, refreshMessages])

  useEffect(() => {
    chatLog.current?.scrollTo?.({ top: chatLog.current.scrollHeight })
  }, [messages])

  const lastQuizId = lastQuiz?.liveQuizId ?? null
  useEffect(() => {
    if (isProfessor || !lastQuizId || snapshot?.status === 'QUIZ_OPEN') return
    const load = () => { void getMySubmission(lastQuizId).then(setMySubmission).catch(() => {}) }
    load()
    const timer = window.setInterval(load, 3000)
    return () => window.clearInterval(timer)
  }, [isProfessor, lastQuizId, snapshot?.status])

  async function act(work: () => Promise<unknown>) {
    if (pending) return
    setPending(true); setError(null)
    try { await work(); await refresh() } catch (reason) { setError(messageOf(reason)) }
    finally { setPending(false) }
  }

  function sendChat(event: FormEvent) {
    event.preventDefault()
    const text = chatText.trim()
    if (!text) return
    try { socket.current?.sendChat(text); setChatText('') } catch (reason) { setError(messageOf(reason)) }
  }

  const serverNow = now + clockOffset
  const current = snapshot?.currentQuiz
  const question = current?.question as LiveQuestion | undefined
  const remainingSec = current ? Math.max(0, (Date.parse(current.deadlineAt) - serverNow) / 1000) : 0

  function playbackPosition(at: number) {
    const playback = snapshot?.playback
    if (!playback) return 0
    if (!playback.playing || !playback.positionUpdatedAt) return playback.positionSec
    return Math.max(0, playback.positionSec + (at - Date.parse(playback.positionUpdatedAt)) / 1000)
  }
  const positionSec = playbackPosition(serverNow)

  function currentPlaybackPosition() {
    return playbackPosition(Date.now() + clockOffset)
  }

  const seekSec = parseClock(seekText)
  function seek() {
    if (typeof seekSec !== 'number') { setError('이동할 위치를 분:초 형식으로 입력해 주세요. 예) 3:50'); return }
    void act(async () => { await controlPlayback(sessionId, 'SEEK', seekSec); setSeekText('') })
  }

  if (!snapshot) return <div className="page"><button className="link" onClick={onBack}>← 수업 상세</button><p role="status">라이브 방을 불러오는 중입니다.</p>{error && <p className="notice error">{error}</p>}</div>

  const quizQuestion = (isProfessor ? question ?? lastQuiz?.question : question) as LiveQuestion | undefined
  const quizOpen = snapshot.status === 'QUIZ_OPEN' && current
  const maxScore = (lastQuiz?.question as QuestionResponse | undefined)?.maxScore
  const canControl = snapshot.status === 'PLAYING' || snapshot.status === 'QUIZ_CLOSED'

  return <div className="page live-page">
    <div className="page-head live-head">
      <div>
        <button className="link" onClick={onBack}>← 수업 상세</button>
        <h1>{course.title} · 라이브</h1>
      </div>
      <span className={`session-status status-${snapshot.status.toLowerCase()}`}>{SESSION_STATUS_LABEL[snapshot.status]}</span>
    </div>
    {error && <p className="notice error" role="alert">{error}</p>}
    {snapshot.status === 'ENDED' && <div className="notice ok ended-banner">수업이 종료되었습니다. <button className="primary small" onClick={onReplay}>다시보기</button></div>}

    <div className="live-layout">
      <section className="live-main">
        <div className="panel live-stage">
          {snapshot.status === 'WAITING'
            ? <div className="live-waiting"><p>수업 시작을 기다리고 있습니다.</p>{snapshot.scheduledStartAt && <p className="muted">예정 시각 {new Date(snapshot.scheduledStartAt).toLocaleString('ko-KR')}</p>}</div>
            : snapshot.status === 'ENDED'
              ? <div className="live-waiting"><p>라이브 수업이 끝났습니다. 다시보기에서 영상과 문제를 다시 볼 수 있습니다.</p></div>
              : <HlsPlayer source={snapshot.hlsUrl} playback={snapshot.playback} serverTime={snapshot.serverTime} />}

          {isProfessor && snapshot.status !== 'ENDED' && <div className="live-controls">
            {snapshot.status === 'WAITING' && <button className="primary" disabled={pending} onClick={() => void act(() => startLiveSession(sessionId))}>수업 시작</button>}
            {snapshot.status !== 'WAITING' && <>
              <div className="control-group">
                <button disabled={pending || !canControl} onClick={() => void act(() => controlPlayback(sessionId, snapshot.playback?.playing ? 'PAUSE' : 'PLAY', currentPlaybackPosition()))}>{snapshot.playback?.playing ? '일시정지' : '재생'}</button>
                <span className="clock-display">현재 <b className="clock">{formatClock(positionSec)}</b></span>
              </div>
              <form className="control-group" onSubmit={(event) => { event.preventDefault(); seek() }}>
                <input aria-label="이동할 위치" className="seek-input" placeholder="분:초" value={seekText} disabled={!canControl}
                  aria-invalid={seekSec === null} onChange={(event) => setSeekText(event.target.value)} />
                <button type="submit" disabled={pending || !canControl || seekText.trim() === ''}>이동</button>
              </form>
              <div className="control-group grow">
                <select aria-label="출제할 문제" value={quizToOpen} disabled={!canControl} onChange={(event) => setQuizToOpen(event.target.value)}>
                  <option value="">출제할 문제 선택</option>
                  {questions.map((item) => <option key={item.questionId} value={item.questionId}>
                    {item.triggerSec != null ? `[${formatClock(item.triggerSec)}] ` : ''}{item.title} · {TYPE_LABEL[item.type]}
                  </option>)}
                </select>
                <button disabled={pending || !canControl || !quizToOpen} onClick={() => void act(async () => { await openLiveQuiz(sessionId, Number(quizToOpen)); setQuizToOpen('') })}>문제 출제</button>
              </div>
              {quizOpen && <button disabled={pending} onClick={() => void act(() => closeLiveQuiz(current.liveQuizId))}>문제 마감</button>}
            </>}
            <button className="danger end-session" disabled={pending} onClick={() => { if (window.confirm('라이브 수업을 종료할까요? 종료하면 다시 시작할 수 없습니다.')) void act(() => endLiveSession(sessionId)) }}>수업 종료</button>
          </div>}
        </div>

        {quizQuestion && (quizOpen || isProfessor) && <section className="panel current-quiz">
          <div className="quiz-head">
            <span className={`badge type-${quizQuestion.type.toLowerCase()}`}>{TYPE_LABEL[quizQuestion.type]}</span>
            <h2>{quizQuestion.title}</h2>
            {quizOpen
              ? <span className={`countdown ${remainingSec <= 10 ? 'urgent' : ''}`}>남은 시간 <b className="clock">{formatClock(Math.ceil(remainingSec))}</b></span>
              : <span className="countdown done">마감됨</span>}
          </div>
          <p className="quiz-content">{quizQuestion.content}</p>

          {isProfessor && <>
            {quizQuestion.type === 'CODE' && <p className="muted">언어: {quizQuestion.languages?.map((item) => LANGUAGE_LABEL[item]).join(', ')}</p>}
            {quizQuestion.type === 'DRAWING' && isNumber(maxScore) && <p className="muted">배점 {maxScore}점 · 교수 직접 채점</p>}
          </>}

          {!isProfessor && quizOpen && <QuizAnswerForm key={current.liveQuizId} liveQuizId={current.liveQuizId}
            question={quizQuestion as StudentQuestion} mySubmissionId={current.mySubmissionId} />}
        </section>}

        {!isProfessor && snapshot.status !== 'QUIZ_OPEN' && mySubmission && <section className="panel my-result">
          <h2>내 제출 결과</h2>
          <p className="result-big">{myResultText(mySubmission)}</p>
          {mySubmission.code?.compileMessage && <pre className="compile-message">{mySubmission.code.compileMessage}</pre>}
          {mySubmission.drawing?.comment && <p>교수 코멘트: {mySubmission.drawing.comment}</p>}
        </section>}

        {isProfessor && lastQuizId && <QuizResultsPanel key={lastQuizId} liveQuizId={lastQuizId} maxScore={maxScore}
          choices={lastQuiz?.question.type === 'MCQ' ? lastQuiz.question.choices : undefined}
          answerIndex={(lastQuiz?.question as QuestionResponse | undefined)?.answerIndex} />}
      </section>

      <aside className="panel chat-panel"><h2>채팅</h2>
        <div className="chat-messages" role="log" ref={chatLog}>
          {messages.length === 0 && <p className="muted chat-empty">아직 메시지가 없습니다.</p>}
          {messages.map((item) => <p key={item.messageId} className={item.senderId === user.userId ? 'mine' : ''}>
            <strong>{item.senderName}</strong>{item.senderRole === 'PROFESSOR' && <span className="badge role">교수</span>} {item.content}
          </p>)}
        </div>
        {snapshot.status !== 'ENDED' && <form onSubmit={sendChat}><input aria-label="채팅 메시지" maxLength={500} value={chatText} onChange={(event) => setChatText(event.target.value)} /><button disabled={!chatText.trim()}>보내기</button></form>}
      </aside>
    </div>
  </div>
}
