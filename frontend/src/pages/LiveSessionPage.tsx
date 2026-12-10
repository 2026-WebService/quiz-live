import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { closeLiveQuiz, controlPlayback, endLiveSession, getChatMessages, getLiveSession, getMySubmission, getQuestions, getQuizResults, getSubmission, getSubmissionResult, getSubmissions, openLiveQuiz, reviewDrawing, startLiveSession, submitChoice, submitCode, submitDrawing } from '../api/api'
import { requestBlob } from '../api/client'
import { connectLiveSocket } from '../api/liveSocket'
import DrawingPad from '../components/DrawingPad'
import HlsPlayer from '../components/HlsPlayer'
import { formatClock, judgeStatusLabel, LANGUAGE_LABEL, parseClock, SESSION_STATUS_LABEL, verdictLabel } from '../format'
import type { ApiError, ChatMessage, CourseResponse, Language, LiveSessionSnapshot, QuestionResponse, QuestionType, QuizResults, StudentQuestion, SubmissionDetail, SubmissionSummary, User } from '../types'

interface Props { course: CourseResponse; sessionId: number; user: User; onBack: () => void; onReplay: () => void }
type LiveQuestion = StudentQuestion | QuestionResponse

const TYPE_LABEL: Record<QuestionType, string> = { MCQ: '객관식', CODE: '코드', DRAWING: '그림' }
const messageOf = (error: unknown) => (error as ApiError)?.message ?? (error as Error)?.message ?? '요청에 실패했습니다.'
const isNumber = (value: unknown): value is number => typeof value === 'number' && Number.isFinite(value)

function submissionResultText(item: SubmissionSummary, type: QuestionType | undefined) {
  if (type === 'MCQ' || item.correct != null) return item.correct ? '정답' : '오답'
  if (type === 'DRAWING') return isNumber(item.score) ? `${item.score}점` : '채점 대기'
  return item.verdict ? verdictLabel(item.verdict) : judgeStatusLabel(item.status)
}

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
  const [stats, setStats] = useState<QuizResults | null>(null)
  const [submissions, setSubmissions] = useState<SubmissionSummary[]>([])
  const [reviewing, setReviewing] = useState<SubmissionDetail | null>(null)
  const [drawingUrl, setDrawingUrl] = useState<string | null>(null)
  const [score, setScore] = useState(0)
  const [comment, setComment] = useState('')

  // 학생 답안
  const [choice, setChoice] = useState<number | null>(null)
  const [language, setLanguage] = useState<Language>('PYTHON')
  const [sourceCode, setSourceCode] = useState('')
  const [drawing, setDrawing] = useState<File | null>(null)
  const [drawingMode, setDrawingMode] = useState<'pad' | 'file'>('pad')
  const [codeSubmissionId, setCodeSubmissionId] = useState<number | null>(null)
  const [result, setResult] = useState<string | null>(null)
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
        const question = next.currentQuiz.question
        if (currentQuizId.current !== next.currentQuiz.liveQuizId) {
          currentQuizId.current = next.currentQuiz.liveQuizId
          setChoice(null); setSourceCode(''); setDrawing(null); setCodeSubmissionId(null); setResult(null); setMySubmission(null)
          setLanguage(question.languages?.[0] ?? 'PYTHON')
        }
        setLastQuiz({ liveQuizId: next.currentQuiz.liveQuizId, question })
        if (next.currentQuiz.mySubmissionId && question.type === 'CODE') setCodeSubmissionId(next.currentQuiz.mySubmissionId)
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

  const lastQuizId = lastQuiz?.liveQuizId ?? null
  useEffect(() => {
    if (!isProfessor || !lastQuizId) return
    const load = () => {
      void getQuizResults(lastQuizId).then(setStats).catch(() => {})
      void getSubmissions(lastQuizId).then(setSubmissions).catch(() => {})
    }
    load()
    const timer = window.setInterval(load, 3000)
    return () => window.clearInterval(timer)
  }, [isProfessor, lastQuizId])

  useEffect(() => {
    if (isProfessor || !lastQuizId || snapshot?.status === 'QUIZ_OPEN') return
    const load = () => { void getMySubmission(lastQuizId).then(setMySubmission).catch(() => {}) }
    load()
    const timer = window.setInterval(load, 3000)
    return () => window.clearInterval(timer)
  }, [isProfessor, lastQuizId, snapshot?.status])

  useEffect(() => () => { if (drawingUrl) URL.revokeObjectURL(drawingUrl) }, [drawingUrl])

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

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (!current || !question || pending) return
    await act(async () => {
      if (question.type === 'DRAWING' && drawing && (drawing.type !== 'image/png' || drawing.size > 5 * 1024 * 1024)) throw new Error('5 MB 이하 PNG 파일을 선택해 주세요.')
      const created = question.type === 'MCQ' && choice !== null ? await submitChoice(current.liveQuizId, choice)
        : question.type === 'CODE' && sourceCode.trim() ? await submitCode(current.liveQuizId, language, sourceCode)
          : question.type === 'DRAWING' && drawing ? await submitDrawing(current.liveQuizId, drawing)
            : null
      if (!created) throw new Error(question.type === 'MCQ' ? '보기를 선택해 주세요.' : question.type === 'CODE' ? '코드를 입력해 주세요.' : '그림을 그리거나 PNG 파일을 선택해 주세요.')
      if (question.type === 'CODE') { setCodeSubmissionId(created.submissionId); setResult('제출 완료 · 채점 대기') }
      else setResult(created.correct == null ? '제출 완료' : created.correct ? '제출 완료 · 정답' : '제출 완료 · 오답')
    })
  }

  async function openReview(item: SubmissionSummary) {
    try {
      const detail = await getSubmission(item.submissionId)
      setReviewing(detail); setScore(detail.drawing?.score ?? 0); setComment(detail.drawing?.comment ?? '')
      const blob = await requestBlob(`/submissions/${item.submissionId}/drawing`)
      setDrawingUrl(URL.createObjectURL(blob))
    } catch (reason) { setError(messageOf(reason)) }
  }

  async function saveReview(event: FormEvent) {
    event.preventDefault()
    if (!reviewing) return
    await act(async () => {
      await reviewDrawing(reviewing.submissionId, score, comment)
      setReviewing(null); setDrawingUrl(null)
      if (lastQuizId) setSubmissions(await getSubmissions(lastQuizId))
    })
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
            {quizQuestion.type === 'MCQ' && <ol className="choice-stats">
              {quizQuestion.choices?.map((item, index) => {
                const count = stats?.choiceCounts?.[index] ?? 0
                const ratio = stats?.submittedCount ? count / stats.submittedCount : 0
                const answer = (quizQuestion as QuestionResponse).answerIndex === index
                return <li key={index} className={answer ? 'answer' : ''}>
                  <span className="choice-text">{item}{answer && ' ✓'}</span>
                  <span className="bar"><span style={{ width: `${ratio * 100}%` }} /></span>
                  <span className="count">{count}명</span>
                </li>
              })}
            </ol>}
            {quizQuestion.type === 'CODE' && <p className="muted">언어: {quizQuestion.languages?.map((item) => LANGUAGE_LABEL[item]).join(', ')}</p>}
            {quizQuestion.type === 'DRAWING' && isNumber(maxScore) && <p className="muted">배점 {maxScore}점 · 교수 직접 채점</p>}
          </>}

          {!isProfessor && quizOpen && <form className="answer-form" onSubmit={submit}>
            {quizQuestion.type === 'MCQ' && <div className="answer-choices">
              {quizQuestion.choices?.map((item, index) => <label key={index} className={`answer-choice ${choice === index ? 'selected' : ''}`}>
                <input type="radio" name="live-choice" checked={choice === index} onChange={() => setChoice(index)} />{item}
              </label>)}
            </div>}
            {quizQuestion.type === 'CODE' && <>
              {'sampleTestCases' in quizQuestion && quizQuestion.sampleTestCases?.length ? <div className="samples">
                {quizQuestion.sampleTestCases.map((sample, index) => <div key={index} className="sample">
                  <div><small className="muted">예제 입력 {index + 1}</small><pre>{sample.input || '(없음)'}</pre></div>
                  <div><small className="muted">예제 출력 {index + 1}</small><pre>{sample.expectedOutput}</pre></div>
                </div>)}
                {isNumber((quizQuestion as StudentQuestion).totalTestCaseCount) && <small className="muted">채점 테스트 케이스 {(quizQuestion as StudentQuestion).totalTestCaseCount}개</small>}
              </div> : null}
              <label className="inline-label">언어
                <select value={language} onChange={(event) => setLanguage(event.target.value as Language)}>
                  {quizQuestion.languages?.map((item) => <option key={item} value={item}>{LANGUAGE_LABEL[item]}</option>)}
                </select>
              </label>
              <textarea className="code-input-area" rows={12} aria-label="소스 코드" spellCheck={false} value={sourceCode} onChange={(event) => setSourceCode(event.target.value)} />
            </>}
            {quizQuestion.type === 'DRAWING' && <>
              <div className="segmented">
                <button type="button" className={drawingMode === 'pad' ? 'active' : ''} onClick={() => { setDrawingMode('pad'); setDrawing(null) }}>직접 그리기</button>
                <button type="button" className={drawingMode === 'file' ? 'active' : ''} onClick={() => { setDrawingMode('file'); setDrawing(null) }}>PNG 파일 올리기</button>
              </div>
              {drawingMode === 'pad'
                ? <DrawingPad onChange={setDrawing} />
                : <label>PNG 답안<input type="file" accept="image/png" onChange={(event) => setDrawing(event.target.files?.[0] ?? null)} /></label>}
            </>}
            {current?.mySubmissionId && !result && <p className="muted">이미 제출했습니다. 다시 제출하면 마지막 답안으로 채점됩니다.</p>}
            <div className="answer-actions">
              {result && <p role="status" className="submit-result">{result}</p>}
              <button className="primary" disabled={pending}>답안 제출</button>
            </div>
          </form>}
        </section>}

        {!isProfessor && snapshot.status !== 'QUIZ_OPEN' && mySubmission && <section className="panel my-result">
          <h2>내 제출 결과</h2>
          <p className="result-big">{myResultText(mySubmission)}</p>
          {mySubmission.code?.compileMessage && <pre className="compile-message">{mySubmission.code.compileMessage}</pre>}
          {mySubmission.drawing?.comment && <p>교수 코멘트: {mySubmission.drawing.comment}</p>}
        </section>}

        {isProfessor && stats && <section className="panel quiz-results">
          <h2>문제 결과</h2>
          <div className="stat-row">
            <div><small className="muted">제출</small><b>{stats.submittedCount}명</b></div>
            {isNumber(stats.correctRate) && <div><small className="muted">정답률</small><b>{Math.round(stats.correctRate * 100)}%</b></div>}
            {isNumber(stats.reviewedCount) && <div><small className="muted">채점 완료</small><b>{stats.reviewedCount}명</b></div>}
            {isNumber(stats.averageScore) && <div><small className="muted">평균 점수</small><b>{stats.averageScore.toFixed(1)}점</b></div>}
          </div>
          {stats.verdictCounts && Object.keys(stats.verdictCounts).length > 0 && <p className="muted">
            {Object.entries(stats.verdictCounts).map(([verdict, count]) => `${verdictLabel(verdict)} ${count}명`).join(' · ')}
          </p>}
          {submissions.length === 0 ? <p className="muted">아직 제출한 학생이 없습니다.</p> : <ul className="submission-list">
            {submissions.map((item) => <li key={item.submissionId}>
              <strong>{item.studentName}</strong>
              <span className="muted">{new Date(item.submittedAt).toLocaleTimeString('ko-KR')}</span>
              <span className={`result-tag ${item.correct === true || item.verdict === 'ACCEPTED' ? 'ok' : item.correct === false || (item.verdict && item.verdict !== 'ACCEPTED') ? 'bad' : ''}`}>{submissionResultText(item, stats.type)}</span>
              {stats.type === 'DRAWING' && <button className="small" onClick={() => void openReview(item)}>그림 채점</button>}
            </li>)}
          </ul>}
        </section>}

        {reviewing && <form className="panel review-form" onSubmit={saveReview}>
          <h2>{reviewing.studentName} 그림 채점</h2>
          {drawingUrl ? <img className="drawing-preview" src={drawingUrl} alt="제출한 그림" /> : <p className="muted">그림을 불러오는 중…</p>}
          <label>점수{isNumber(maxScore) && ` (최대 ${maxScore}점)`}<input type="number" min={0} max={maxScore} value={score} onChange={(event) => setScore(Number(event.target.value))} /></label>
          <label>코멘트<textarea value={comment} onChange={(event) => setComment(event.target.value)} /></label>
          <div className="form-actions">
            <button type="button" onClick={() => { setReviewing(null); setDrawingUrl(null) }}>닫기</button>
            <button className="primary">저장</button>
          </div>
        </form>}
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
