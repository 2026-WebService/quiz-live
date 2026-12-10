import { useCallback, useEffect, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { closeLiveQuiz, controlPlayback, endLiveSession, getChatMessages, getLiveSession, getMySubmission, getQuestions, getQuizResults, getSubmission, getSubmissionResult, getSubmissions, openLiveQuiz, reviewDrawing, startLiveSession, submitChoice, submitCode, submitDrawing } from '../api/api'
import { requestBlob } from '../api/client'
import { connectLiveSocket } from '../api/liveSocket'
import HlsPlayer from '../components/HlsPlayer'
import type { ApiError, ChatMessage, CourseResponse, Language, LiveSessionSnapshot, QuestionResponse, QuizResults, StudentQuestion, SubmissionDetail, SubmissionSummary, User } from '../types'

interface Props { course: CourseResponse; sessionId: number; user: User; onBack: () => void; onReplay: () => void }
const messageOf = (error: unknown) => (error as ApiError)?.message ?? (error as Error)?.message ?? '요청에 실패했습니다.'

export default function LiveSessionPage({ course, sessionId, user, onBack, onReplay }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [snapshot, setSnapshot] = useState<LiveSessionSnapshot | null>(null)
  const [questions, setQuestions] = useState<QuestionResponse[]>([])
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [chatText, setChatText] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [pending, setPending] = useState(false)
  const [choice, setChoice] = useState<number | null>(null)
  const [language, setLanguage] = useState<Language>('PYTHON')
  const [sourceCode, setSourceCode] = useState('')
  const [drawing, setDrawing] = useState<File | null>(null)
  const [codeSubmissionId, setCodeSubmissionId] = useState<number | null>(null)
  const [result, setResult] = useState<string | null>(null)
  const [mySubmission, setMySubmission] = useState<SubmissionDetail | null>(null)
  const [lastQuizId, setLastQuizId] = useState<number | null>(null)
  const [stats, setStats] = useState<QuizResults | null>(null)
  const [submissions, setSubmissions] = useState<SubmissionSummary[]>([])
  const [reviewing, setReviewing] = useState<SubmissionDetail | null>(null)
  const [drawingUrl, setDrawingUrl] = useState<string | null>(null)
  const [score, setScore] = useState(0)
  const [comment, setComment] = useState('')
  const socket = useRef<ReturnType<typeof connectLiveSocket> | null>(null)
  const afterId = useRef<number | undefined>(undefined)
  const snapshotReceivedAt = useRef(0)
  const currentQuizId = useRef<number | null>(null)

  const refresh = useCallback(async () => {
    try {
      const next = await getLiveSession(sessionId)
      snapshotReceivedAt.current = Date.now()
      setSnapshot(next)
      if (next.currentQuiz) {
        if (currentQuizId.current !== next.currentQuiz.liveQuizId) {
          currentQuizId.current = next.currentQuiz.liveQuizId
          setChoice(null); setSourceCode(''); setDrawing(null); setCodeSubmissionId(null); setResult(null); setMySubmission(null)
        }
        setLastQuizId(next.currentQuiz.liveQuizId)
        if (next.currentQuiz.mySubmissionId && next.currentQuiz.question.type === 'CODE') setCodeSubmissionId(next.currentQuiz.mySubmissionId)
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
    if (!codeSubmissionId) return
    let active = true
    const check = () => getSubmissionResult(codeSubmissionId).then((response) => {
      if (active && response.status === 'DONE' && response.result) setResult(`${response.result.verdict} · ${response.result.passedCount}/${response.result.totalCount}`)
    }).catch(() => {})
    void check()
    const timer = window.setInterval(() => { if (!result || result === '제출 완료 · 채점 중') void check() }, 1000)
    return () => { active = false; window.clearInterval(timer) }
  }, [codeSubmissionId, result])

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

  const current = snapshot?.currentQuiz
  const question = current?.question as StudentQuestion | QuestionResponse | undefined
  function currentPlaybackPosition() {
    if (!snapshot?.playback) return 0
    const playback = snapshot.playback
    if (!playback.playing || !playback.positionUpdatedAt) return playback.positionSec
    const elapsedAtSnapshot = (Date.parse(snapshot.serverTime) - Date.parse(playback.positionUpdatedAt)) / 1000
    const elapsedSinceSnapshot = (Date.now() - snapshotReceivedAt.current) / 1000
    return Math.max(0, playback.positionSec + elapsedAtSnapshot + elapsedSinceSnapshot)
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
      if (!created) throw new Error('답안을 입력해 주세요.')
      if (question.type === 'CODE') setCodeSubmissionId(created.submissionId)
      setResult(question.type === 'CODE' ? '제출 완료 · 채점 중' : created.correct === undefined ? '제출 완료' : created.correct ? '제출 완료 · 정답' : '제출 완료 · 오답')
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

  if (!snapshot) return <div className="page"><button className="link" onClick={onBack}>← 수업 상세</button><p role="status">라이브 방을 불러오는 중입니다.</p>{error && <p className="notice error">{error}</p>}</div>
  return <div className="page live-page">
    <div className="page-head"><div><button className="link" onClick={onBack}>← 수업 상세</button><h1>{course.title} · 라이브</h1><p className="muted">상태: {snapshot.status}</p></div></div>
    {error && <p className="notice error" role="alert">{error}</p>}
    {snapshot.status === 'ENDED' && <button className="primary" onClick={onReplay}>다시보기</button>}
    <div className="live-layout">
      <section className="panel live-main">
        {snapshot.status === 'WAITING' ? <p>수업 시작을 기다리고 있습니다.</p>
          : <HlsPlayer source={snapshot.hlsUrl} playback={snapshot.playback} serverTime={snapshot.serverTime} />}
        {isProfessor && snapshot.status !== 'ENDED' && <div className="live-controls">
          {snapshot.status === 'WAITING' && <button className="primary" disabled={pending} onClick={() => void act(() => startLiveSession(sessionId))}>수업 시작</button>}
          {(snapshot.status === 'PLAYING' || snapshot.status === 'QUIZ_CLOSED') && <>
            <button disabled={pending} onClick={() => void act(() => controlPlayback(sessionId, snapshot.playback?.playing ? 'PAUSE' : 'PLAY', currentPlaybackPosition()))}>{snapshot.playback?.playing ? '일시정지' : '재생'}</button>
            <label>이동할 위치(초) <input type="number" min="0" id="seek-position" defaultValue={Math.floor(snapshot.playback?.positionSec ?? 0)} /></label>
            <button disabled={pending} onClick={() => { const position = Number((document.getElementById('seek-position') as HTMLInputElement).value); if (Number.isFinite(position) && position >= 0) void act(() => controlPlayback(sessionId, 'SEEK', position)) }}>이동</button>
            <select aria-label="출제할 문제" id="quiz-select"><option value="">문제 선택</option>{questions.map((item) => <option key={item.questionId} value={item.questionId}>{item.title}</option>)}</select>
            <button disabled={pending} onClick={() => { const id = Number((document.getElementById('quiz-select') as HTMLSelectElement).value); if (id) void act(() => openLiveQuiz(sessionId, id)) }}>문제 출제</button>
          </>}
          {snapshot.status === 'QUIZ_OPEN' && current && <button disabled={pending} onClick={() => void act(() => closeLiveQuiz(current.liveQuizId))}>문제 마감</button>}
          <button className="danger" disabled={pending} onClick={() => { if (window.confirm('라이브 수업을 종료할까요?')) void act(() => endLiveSession(sessionId)) }}>수업 종료</button>
        </div>}
        {current && question && <div className="panel current-quiz">
          <h2>{question.title}</h2><p>{question.content}</p><p className="muted">마감: {new Date(current.deadlineAt).toLocaleTimeString('ko-KR')}</p>
          {!isProfessor && <form onSubmit={submit}>
            {question.type === 'MCQ' && question.choices?.map((item, index) => <label key={index} className="choice-row"><input type="radio" name="live-choice" checked={choice === index} onChange={() => setChoice(index)} />{item}</label>)}
            {question.type === 'CODE' && <><select value={language} onChange={(event) => setLanguage(event.target.value as Language)}>{question.languages?.map((item) => <option key={item}>{item}</option>)}</select><textarea rows={12} aria-label="소스 코드" value={sourceCode} onChange={(event) => setSourceCode(event.target.value)} /></>}
            {question.type === 'DRAWING' && <label>PNG 답안<input type="file" accept="image/png" onChange={(event) => setDrawing(event.target.files?.[0] ?? null)} /></label>}
            <button className="primary" disabled={pending}>답안 제출</button>
            {result && <p role="status">{result}</p>}
          </form>}
        </div>}
        {!isProfessor && snapshot.status !== 'QUIZ_OPEN' && mySubmission && <section className="panel">
          <h2>내 제출 결과</h2>
          <p>{mySubmission.type === 'MCQ' ? (mySubmission.mcq?.correct ? '정답' : '오답')
            : mySubmission.type === 'CODE' ? (mySubmission.code?.verdict ?? mySubmission.status)
            : mySubmission.drawing?.score === null || mySubmission.drawing?.score === undefined ? '교수 채점 대기' : `${mySubmission.drawing.score}점`}</p>
          {mySubmission.drawing?.comment && <p>{mySubmission.drawing.comment}</p>}
        </section>}
        {isProfessor && stats && <section className="panel"><h2>문제 결과</h2><p>제출 {stats.submittedCount}명 {stats.correctRate !== undefined && `· 정답률 ${Math.round(stats.correctRate * 100)}%`}</p>
          <ul>{submissions.map((item) => <li key={item.submissionId}>{item.studentName} · {item.status} {item.score !== undefined && `· ${item.score}점`}
            {stats.type === 'DRAWING' && <button className="small" onClick={() => void openReview(item)}>그림 채점</button>}</li>)}</ul></section>}
        {reviewing && <form className="panel" onSubmit={(event) => { event.preventDefault(); void act(async () => { await reviewDrawing(reviewing.submissionId, score, comment); setReviewing(null) }) }}>
          <h2>{reviewing.studentName} 그림 채점</h2>{drawingUrl && <img className="drawing-preview" src={drawingUrl} alt="제출한 그림" />}
          <label>점수<input type="number" min="0" value={score} onChange={(event) => setScore(Number(event.target.value))} /></label>
          <label>코멘트<textarea value={comment} onChange={(event) => setComment(event.target.value)} /></label><button className="primary">저장</button>
        </form>}
      </section>
      <aside className="panel chat-panel"><h2>채팅</h2><div className="chat-messages" role="log">{messages.map((item) => <p key={item.messageId}><strong>{item.senderName}</strong> {item.content}</p>)}</div>
        {snapshot.status !== 'ENDED' && <form onSubmit={sendChat}><input aria-label="채팅 메시지" maxLength={500} value={chatText} onChange={(event) => setChatText(event.target.value)} /><button>보내기</button></form>}
      </aside>
    </div>
  </div>
}
