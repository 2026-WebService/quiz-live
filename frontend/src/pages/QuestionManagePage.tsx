import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { createQuestion, deleteQuestion, deleteVideo, getQuestions, getVideoStatus, getVideos, updateQuestion, uploadVideo } from '../api/api'
import type { ApiError, CourseResponse, Language, QuestionResponse, QuestionType, TestCase, VideoStatusResponse, VideoSummary } from '../types'

const TYPE_LABEL: Record<QuestionType, string> = { MCQ: '객관식', CODE: '코드', DRAWING: '그림' }
const STATUS_LABEL: Record<VideoSummary['status'], string> = {
  PENDING: '대기', TRANSCODING: '변환 중', READY: '준비됨', FAILED: '실패',
}

const formatDuration = (sec: number | null) => sec === null ? '길이 확인 중' : `${Math.floor(sec / 60)}분 ${Math.floor(sec % 60)}초`

interface Props {
  course: CourseResponse
  onBack: () => void
}

export default function QuestionManagePage({ course, onBack }: Props) {
  const [videos, setVideos] = useState<VideoSummary[]>([])
  const [videoStatuses, setVideoStatuses] = useState<Record<number, VideoStatusResponse>>({})
  const [selected, setSelected] = useState<VideoSummary | null>(null)
  const [questions, setQuestions] = useState<QuestionResponse[]>([])

  const [type, setType] = useState<QuestionType>('MCQ')
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [timeLimitSec, setTimeLimitSec] = useState(60)
  const [triggerSec, setTriggerSec] = useState('')
  const [editingId, setEditingId] = useState<number | null>(null)
  const [choices, setChoices] = useState(['', ''])
  const [answerIndex, setAnswerIndex] = useState(0)
  const [maxScore, setMaxScore] = useState(10)
  const [languages, setLanguages] = useState<Language[]>(['PYTHON'])
  const [testCases, setTestCases] = useState<TestCase[]>([{ input: '', expectedOutput: '', sample: true }])
  const [error, setError] = useState<string | null>(null)
  const [videoFile, setVideoFile] = useState<File | null>(null)
  const [videoTitle, setVideoTitle] = useState('')
  const [videoDescription, setVideoDescription] = useState('')
  const [uploading, setUploading] = useState(false)
  const selectedVideoId = selected?.videoId

  useEffect(() => {
    let alive = true
    getVideos(course.courseId).then((list) => {
      if (!alive) return
      setVideos(list)
      setSelected(list.find((v) => v.status === 'READY') ?? list[0] ?? null)
    }).catch((reason: ApiError) => { if (alive) setError(reason.message) })
    return () => { alive = false }
  }, [course.courseId])

  useEffect(() => {
    if (!videos.some((video) => video.status === 'PENDING' || video.status === 'TRANSCODING')) return
    const timer = window.setInterval(() => {
      videos.filter((video) => video.status === 'PENDING' || video.status === 'TRANSCODING')
        .forEach((video) => { void getVideoStatus(video.videoId).then((status) => setVideoStatuses((previous) => ({ ...previous, [video.videoId]: status }))).catch(() => {}) })
      getVideos(course.courseId).then((list) => {
        setVideos(list)
        setSelected((previous) => list.find((video) => video.videoId === previous?.videoId) ?? list[0] ?? null)
      }).catch((reason: ApiError) => setError(reason.message))
    }, 3000)
    return () => window.clearInterval(timer)
  }, [course.courseId, videos])

  useEffect(() => {
    let alive = true
    if (selectedVideoId) getQuestions(selectedVideoId)
      .then((list) => { if (alive) { setQuestions(list); setError(null) } })
      .catch((reason: ApiError) => { if (alive) setError(reason.message) })
    return () => { alive = false }
  }, [selectedVideoId])

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    if (!selected) return
    try {
      const body = {
        type, title, content, timeLimitSec,
        ...(triggerSec !== '' ? { triggerSec: Number(triggerSec) } : {}),
        ...(type === 'MCQ' ? { choices: choices.map((c) => c.trim()), answerIndex } : {}),
        ...(type === 'DRAWING' ? { maxScore } : {}),
        ...(type === 'CODE' ? { languages, testCases } : {}),
      }
      const saved = editingId === null ? await createQuestion(selected.videoId, body)
        : await updateQuestion(editingId, body)
      setQuestions((prev) => editingId === null ? [...prev, saved] : prev.map((question) => question.questionId === editingId ? saved : question))
      setEditingId(null); setTriggerSec(''); setTitle(''); setContent(''); setChoices(['', '']); setAnswerIndex(0); setError(null)
    } catch (err) {
      const apiError = err as ApiError
      setError(`${apiError.httpStatus} ${apiError.code} · ${apiError.message}`)
    }
  }

  async function handleDelete(questionId: number) {
    try {
      await deleteQuestion(questionId)
      setQuestions((prev) => prev.filter((q) => q.questionId !== questionId))
    } catch (reason) { setError((reason as ApiError).message) }
  }

  function beginEdit(question: QuestionResponse) {
    setEditingId(question.questionId); setType(question.type); setTitle(question.title); setContent(question.content)
    setTimeLimitSec(question.timeLimitSec); setTriggerSec(question.triggerSec === undefined ? '' : String(question.triggerSec))
    setChoices(question.choices ?? ['', '']); setAnswerIndex(question.answerIndex ?? 0)
    setMaxScore(question.maxScore ?? 10); setLanguages(question.languages ?? ['PYTHON'])
    setTestCases(question.testCases ?? [{ input: '', expectedOutput: '', sample: true }])
  }

  function selectVideo(video: VideoSummary) {
    setSelected(video)
    setEditingId(null)
  }

  async function handleUpload(event: FormEvent) {
    event.preventDefault()
    if (!videoFile || !videoTitle.trim() || uploading) return
    setUploading(true); setError(null)
    try {
      const created = await uploadVideo(course.courseId, videoFile, videoTitle.trim(), videoDescription)
      const list = await getVideos(course.courseId)
      setVideos(list)
      setSelected(list.find((video) => video.videoId === created.videoId) ?? list[0] ?? null)
      setEditingId(null)
      setVideoFile(null); setVideoTitle(''); setVideoDescription('')
    } catch (reason) { setError((reason as ApiError).message) }
    finally { setUploading(false) }
  }

  async function handleDeleteVideo(videoId: number) {
    if (!window.confirm('이 영상을 삭제할까요? 등록된 문제도 함께 삭제될 수 있습니다.')) return
    try {
      await deleteVideo(videoId)
      const list = videos.filter((video) => video.videoId !== videoId)
      setVideos(list); setSelected(list[0] ?? null); setEditingId(null); setQuestions([])
    } catch (reason) { setError((reason as ApiError).message) }
  }

  return (
    <div className="page">
      <div className="page-head">
        <div>
          <button className="link" onClick={onBack}>← 내 수업</button>
          <h1>{course.title} · 문제 관리</h1>
          <p className="muted">영상을 고르고 수업 중 출제할 문제를 미리 등록합니다. 변환이 끝난 영상만 라이브 방에 쓸 수 있습니다.</p>
        </div>
      </div>

      <div className="split">
        <aside className="panel video-list">
          <strong>강의 영상</strong>
          <form className="video-upload-form" onSubmit={handleUpload}>
            <label>영상 제목<input required value={videoTitle} onChange={(event) => setVideoTitle(event.target.value)} /></label>
            <label>설명<input value={videoDescription} onChange={(event) => setVideoDescription(event.target.value)} /></label>
            <label>영상 파일<input required type="file" accept="video/*" onChange={(event) => setVideoFile(event.target.files?.[0] ?? null)} /></label>
            <button className="primary" disabled={uploading || !videoFile}>{uploading ? '업로드 중…' : '영상 업로드'}</button>
          </form>
          {videos.map((video) => (
            <div key={video.videoId} className="video-list-row">
              <button type="button" className={`video-item ${selected?.videoId === video.videoId ? 'active' : ''}`} onClick={() => selectVideo(video)}>
                <span>{video.title}</span><small className="muted">{formatDuration(video.durationSec)}</small>
                <span className={`badge status-${video.status.toLowerCase()}`}>{STATUS_LABEL[video.status]}</span>
                {videoStatuses[video.videoId] && <small>{videoStatuses[video.videoId].progress}% {videoStatuses[video.videoId].failureReason ?? ''}</small>}
              </button>
              <button type="button" className="danger small" onClick={() => handleDeleteVideo(video.videoId)}>삭제</button>
            </div>
          ))}
        </aside>

        <section className="question-area">
          <div className="panel">
            <strong>등록된 문제 {questions.length}개</strong>
            <ul className="question-list">
              {questions.map((q, i) => (
                <li key={q.questionId}>
                  <div className="q-head">
                    <span className={`badge type-${q.type.toLowerCase()}`}>{TYPE_LABEL[q.type]}</span>
                    <b>{i + 1}. {q.title}</b>
                    <span className="muted">제한 {q.timeLimitSec}초</span>
                    <button className="small" onClick={() => beginEdit(q)}>수정</button>
                    <button className="danger small" onClick={() => handleDelete(q.questionId)}>삭제</button>
                  </div>
                  <p>{q.content}</p>
                  {q.choices && (
                    <ol className="choices">
                      {q.choices.map((c, idx) => <li key={idx} className={idx === q.answerIndex ? 'answer' : ''}>{c}{idx === q.answerIndex && ' ✓'}</li>)}
                    </ol>
                  )}
                  {q.languages && <p className="muted">언어: {q.languages.join(', ')} · 테스트케이스 {q.testCases?.length ?? 0}개 (공개 {q.testCases?.filter((t) => t.sample).length ?? 0}개)</p>}
                  {q.maxScore !== undefined && <p className="muted">배점 {q.maxScore}점 · 교수 직접 채점</p>}
                </li>
              ))}
            </ul>
          </div>

          <form className="panel question-form" onSubmit={handleSubmit}>
            <strong>{editingId === null ? '문제 추가' : '문제 수정'}</strong>
            <div className="row">
              <label>유형
                <select value={type} disabled={editingId !== null} onChange={(e) => setType(e.target.value as QuestionType)}>
                  <option value="MCQ">객관식</option>
                  <option value="CODE">코드</option>
                  <option value="DRAWING">그림</option>
                </select>
              </label>
              <label className="grow">제목<input value={title} onChange={(e) => setTitle(e.target.value)} /></label>
              <label>제한 시간(초)<input type="number" min={1} max={3600} value={timeLimitSec} onChange={(e) => setTimeLimitSec(Number(e.target.value))} /></label>
              <label>영상 위치(초, 선택)<input type="number" min={0} max={86400} value={triggerSec} onChange={(e) => setTriggerSec(e.target.value)} /></label>
            </div>
            <label>내용<textarea rows={2} value={content} onChange={(e) => setContent(e.target.value)} /></label>
            {type === 'MCQ' && (
              <div className="choice-editor">
                {choices.map((choice, idx) => (
                  <label key={idx} className="choice-row">
                    <input type="radio" name="answer" checked={answerIndex === idx} onChange={() => setAnswerIndex(idx)} />
                    <input placeholder={`보기 ${idx + 1}`} value={choice}
                      onChange={(e) => setChoices((prev) => prev.map((c, i) => (i === idx ? e.target.value : c)))} />
                  </label>
                ))}
                {choices.length < 10 && <button type="button" className="small" onClick={() => setChoices((prev) => [...prev, ''])}>+ 보기 추가</button>}
              </div>
            )}
            {type === 'DRAWING' && (
              <label>배점<input type="number" min={1} value={maxScore} onChange={(e) => setMaxScore(Number(e.target.value))} /></label>
            )}
            {type === 'CODE' && <div className="code-editor">
              <fieldset><legend>허용 언어</legend>{(['PYTHON', 'C', 'JAVA'] as const).map((language) =>
                <label key={language}><input type="checkbox" checked={languages.includes(language)} onChange={(e) => setLanguages((old) => e.target.checked ? [...old, language] : old.filter((item) => item !== language))} />{language}</label>
              )}</fieldset>
              <strong>테스트 케이스</strong>
              {testCases.map((testCase, index) => <div className="test-case-editor" key={index}>
                <label>테스트 입력 {index + 1}<textarea value={testCase.input} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, input: e.target.value } : item))} /></label>
                <label>기대 출력 {index + 1}<textarea value={testCase.expectedOutput} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, expectedOutput: e.target.value } : item))} /></label>
                <label><input type="checkbox" checked={testCase.sample} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, sample: e.target.checked } : item))} />공개 예제</label>
                {testCases.length > 1 && <button type="button" onClick={() => setTestCases((old) => old.filter((_, i) => i !== index))}>삭제</button>}
              </div>)}
              {testCases.length < 50 && <button type="button" onClick={() => setTestCases((old) => [...old, { input: '', expectedOutput: '', sample: false }])}>+ 테스트 케이스</button>}
            </div>}
            {error && <p className="notice error">{error}</p>}
            {editingId !== null && <button type="button" onClick={() => { setEditingId(null); setTitle(''); setContent('') }}>수정 취소</button>}
            <button type="submit" className="primary" disabled={!selected}>{editingId === null ? '등록' : '저장'}</button>
          </form>
        </section>
      </div>
    </div>
  )
}
