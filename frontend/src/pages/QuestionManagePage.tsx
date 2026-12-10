import { useEffect, useId, useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { createQuestion, deleteQuestion, deleteVideo, getQuestions, getVideo, getVideoStatus, getVideos, updateQuestion, uploadVideo } from '../api/api'
import HlsPlayer from '../components/HlsPlayer'
import type { ApiError, CourseResponse, Language, QuestionResponse, QuestionType, TestCase, VideoResponse, VideoStatusResponse, VideoSummary } from '../types'

const TYPE_LABEL: Record<QuestionType, string> = { MCQ: '객관식', CODE: '코드', DRAWING: '그림' }
const STATUS_LABEL: Record<VideoSummary['status'], string> = {
  PENDING: '대기', TRANSCODING: '변환 중', READY: '준비됨', FAILED: '실패',
}
const LANGUAGE_LABEL: Record<Language, string> = { PYTHON: 'Python', C: 'C', JAVA: 'Java' }
const EMPTY_TEST_CASES: TestCase[] = [{ input: '', expectedOutput: '', sample: true }]

const pad = (value: number) => String(value).padStart(2, '0')

/** 초 → "m:ss" 또는 "h:mm:ss" */
function formatClock(totalSec: number): string {
  const sec = Math.max(0, Math.floor(totalSec))
  const hours = Math.floor(sec / 3600)
  const minutes = Math.floor((sec % 3600) / 60)
  return hours > 0 ? `${hours}:${pad(minutes)}:${pad(sec % 60)}` : `${minutes}:${pad(sec % 60)}`
}

/** "3:25", "1:02:05", "205" → 초. 비어 있으면 undefined, 형식이 틀리면 null */
function parseClock(text: string): number | null | undefined {
  const value = text.trim()
  if (value === '') return undefined
  if (!/^\d+(:\d{1,2}){0,2}$/.test(value)) return null
  const parts = value.split(':').map(Number)
  if (parts.slice(1).some((part) => part >= 60)) return null
  return parts.reduce((total, part) => total * 60 + part, 0)
}

const isConverting = (video: VideoSummary) => video.status === 'PENDING' || video.status === 'TRANSCODING'
const formatSize = (bytes: number) => bytes >= 1024 ** 3 ? `${(bytes / 1024 ** 3).toFixed(1)}GB` : `${(bytes / 1024 ** 2).toFixed(1)}MB`

interface Props {
  course: CourseResponse
  onBack: () => void
}

export default function QuestionManagePage({ course, onBack }: Props) {
  const [videos, setVideos] = useState<VideoSummary[]>([])
  const [videoStatuses, setVideoStatuses] = useState<Record<number, VideoStatusResponse>>({})
  const [selected, setSelected] = useState<VideoSummary | null>(null)
  const [questions, setQuestions] = useState<QuestionResponse[]>([])

  const [previewState, setPreviewState] = useState<{ videoId: number; video?: VideoResponse; error?: string } | null>(null)
  const [currentSec, setCurrentSec] = useState(0)
  const [seekTo, setSeekTo] = useState<{ positionSec: number; key: number } | undefined>()

  const [type, setType] = useState<QuestionType>('MCQ')
  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')
  const [timeLimitSec, setTimeLimitSec] = useState(60)
  const [triggerText, setTriggerText] = useState('')
  const [editingId, setEditingId] = useState<number | null>(null)
  const [choices, setChoices] = useState(['', ''])
  const [answerIndex, setAnswerIndex] = useState(0)
  const [maxScore, setMaxScore] = useState(10)
  const [languages, setLanguages] = useState<Language[]>(['PYTHON'])
  const [testCases, setTestCases] = useState<TestCase[]>(EMPTY_TEST_CASES)
  const [error, setError] = useState<string | null>(null)

  const [showUpload, setShowUpload] = useState(false)
  const [videoFile, setVideoFile] = useState<File | null>(null)
  const [videoTitle, setVideoTitle] = useState('')
  const [videoDescription, setVideoDescription] = useState('')
  const [uploading, setUploading] = useState(false)
  const [uploadError, setUploadError] = useState<string | null>(null)
  const [fileInputKey, setFileInputKey] = useState(0)

  const formRef = useRef<HTMLFormElement>(null)
  const previewRef = useRef<HTMLElement>(null)
  const triggerId = useId()
  const selectedVideoId = selected?.videoId
  const selectedReady = selected?.status === 'READY'
  const durationSec = selected?.durationSec ?? null
  const preview = previewState?.videoId === selectedVideoId ? previewState?.video ?? null : null
  const previewError = previewState?.videoId === selectedVideoId ? previewState?.error ?? null : null

  useEffect(() => {
    let alive = true
    getVideos(course.courseId).then((list) => {
      if (!alive) return
      setVideos(list)
      setSelected(list.find((v) => v.status === 'READY') ?? list[0] ?? null)
      if (list.length === 0) setShowUpload(true)
    }).catch((reason: ApiError) => { if (alive) setError(reason.message) })
    return () => { alive = false }
  }, [course.courseId])

  useEffect(() => {
    if (!videos.some(isConverting)) return
    const timer = window.setInterval(() => {
      videos.filter(isConverting)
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

  useEffect(() => {
    let alive = true
    if (!selectedVideoId || !selectedReady) return
    async function loadPreview(videoId: number) {
      try {
        const video = await getVideo(videoId)
        if (alive) setPreviewState({ videoId, video })
      } catch (reason) {
        if (alive) setPreviewState({ videoId, error: (reason as ApiError).message ?? '미리보기를 불러오지 못했습니다.' })
      }
    }
    void loadPreview(selectedVideoId)
    return () => { alive = false }
  }, [selectedVideoId, selectedReady])

  const triggerSec = parseClock(triggerText)
  const triggerTooLate = typeof triggerSec === 'number' && durationSec !== null && triggerSec >= durationSec
  const triggerHint = triggerSec === null ? '분:초 형식으로 입력하세요. 예) 3:25, 1:02:05'
    : triggerTooLate ? `영상 길이(${formatClock(durationSec ?? 0)})보다 앞이어야 합니다.`
      : triggerSec === undefined ? '비워 두면 수업 중 원하는 때에 직접 출제합니다.'
        : `영상 ${formatClock(triggerSec)} 지점에서 출제 (${triggerSec}초)`

  function resetForm() {
    setEditingId(null); setTitle(''); setContent(''); setTriggerText('')
    setChoices(['', '']); setAnswerIndex(0); setMaxScore(10)
    setLanguages(['PYTHON']); setTestCases(EMPTY_TEST_CASES)
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault()
    if (!selected) return
    if (triggerSec === null || triggerTooLate) { setError(`출제 위치: ${triggerHint}`); return }
    try {
      const body = {
        type, title, content, timeLimitSec,
        ...(triggerSec !== undefined ? { triggerSec } : {}),
        ...(type === 'MCQ' ? { choices: choices.map((c) => c.trim()), answerIndex } : {}),
        ...(type === 'DRAWING' ? { maxScore } : {}),
        ...(type === 'CODE' ? { languages, testCases } : {}),
      }
      const saved = editingId === null ? await createQuestion(selected.videoId, body)
        : await updateQuestion(editingId, body)
      setQuestions((prev) => editingId === null ? [...prev, saved] : prev.map((question) => question.questionId === editingId ? saved : question))
      resetForm(); setError(null)
    } catch (err) {
      const apiError = err as ApiError
      setError(`${apiError.httpStatus} ${apiError.code} · ${apiError.message}`)
    }
  }

  async function handleDelete(questionId: number) {
    try {
      await deleteQuestion(questionId)
      setQuestions((prev) => prev.filter((q) => q.questionId !== questionId))
      if (editingId === questionId) resetForm()
    } catch (reason) { setError((reason as ApiError).message) }
  }

  function beginEdit(question: QuestionResponse) {
    setEditingId(question.questionId); setType(question.type); setTitle(question.title); setContent(question.content)
    setTimeLimitSec(question.timeLimitSec); setTriggerText(question.triggerSec == null ? '' : formatClock(question.triggerSec))
    setChoices(question.choices ?? ['', '']); setAnswerIndex(question.answerIndex ?? 0)
    setMaxScore(question.maxScore ?? 10); setLanguages(question.languages ?? ['PYTHON'])
    setTestCases(question.testCases ?? EMPTY_TEST_CASES); setError(null)
    formRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  }

  function jumpTo(positionSec: number) {
    setSeekTo((previous) => ({ positionSec, key: (previous?.key ?? 0) + 1 }))
    previewRef.current?.scrollIntoView?.({ behavior: 'smooth', block: 'start' })
  }

  function selectVideo(video: VideoSummary) {
    setSelected(video)
    setCurrentSec(0)
    resetForm()
  }

  async function handleUpload(event: FormEvent) {
    event.preventDefault()
    if (!videoFile || !videoTitle.trim() || uploading) return
    setUploading(true); setUploadError(null)
    try {
      const created = await uploadVideo(course.courseId, videoFile, videoTitle.trim(), videoDescription)
      const list = await getVideos(course.courseId)
      setVideos(list)
      setSelected(list.find((video) => video.videoId === created.videoId) ?? list[0] ?? null)
      resetForm()
      setVideoFile(null); setVideoTitle(''); setVideoDescription(''); setFileInputKey((key) => key + 1); setShowUpload(false)
    } catch (reason) { setUploadError((reason as ApiError).message) }
    finally { setUploading(false) }
  }

  function chooseFile(file: File | null) {
    setVideoFile(file)
    if (file && !videoTitle.trim()) setVideoTitle(file.name.replace(/\.[^.]+$/, ''))
  }

  async function handleDeleteVideo(videoId: number) {
    if (!window.confirm('이 영상을 삭제할까요? 등록된 문제도 함께 삭제될 수 있습니다.')) return
    try {
      await deleteVideo(videoId)
      const list = videos.filter((video) => video.videoId !== videoId)
      setVideos(list); setQuestions([]); resetForm()
      if (selected?.videoId === videoId) setSelected(list[0] ?? null)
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
          <div className="panel-head">
            <strong>강의 영상 <span className="muted">{videos.length}</span></strong>
            {!showUpload && <button type="button" className="small" onClick={() => setShowUpload(true)}>+ 업로드</button>}
          </div>

          {showUpload && (
            <form className="video-upload-form" onSubmit={handleUpload}>
              <label className="file-drop">
                <input key={fileInputKey} className="visually-hidden" type="file" accept="video/*" onChange={(event) => chooseFile(event.target.files?.[0] ?? null)} />
                {videoFile
                  ? <span className="file-name" title={videoFile.name}>{videoFile.name}<small className="muted">{formatSize(videoFile.size)}</small></span>
                  : <span className="file-placeholder">영상 파일 선택<small className="muted">MP4 등 동영상 파일</small></span>}
              </label>
              <label>영상 제목<input required value={videoTitle} onChange={(event) => setVideoTitle(event.target.value)} /></label>
              <label>설명 (선택)<input value={videoDescription} onChange={(event) => setVideoDescription(event.target.value)} /></label>
              {uploadError && <p className="notice error">{uploadError}</p>}
              <div className="upload-actions">
                {videos.length > 0 && <button type="button" className="small" disabled={uploading} onClick={() => { setShowUpload(false); setUploadError(null) }}>취소</button>}
                <button className="primary small" disabled={uploading || !videoFile || !videoTitle.trim()}>{uploading ? '업로드 중…' : '업로드'}</button>
              </div>
            </form>
          )}

          {videos.length === 0 && !showUpload && <p className="muted empty">아직 올린 영상이 없습니다.</p>}
          <ul className="video-cards">
            {videos.map((video) => {
              const active = selected?.videoId === video.videoId
              const progress = videoStatuses[video.videoId]?.progress ?? 0
              return (
                <li key={video.videoId} className={`video-card ${active ? 'active' : ''}`}>
                  <button type="button" className="video-select" aria-pressed={active} onClick={() => selectVideo(video)}>
                    <span className="video-title" title={video.title}>{video.title}</span>
                    <span className="video-meta">
                      <span className={`badge status-${video.status.toLowerCase()}`}>{STATUS_LABEL[video.status]}</span>
                      <span className="muted">{video.durationSec === null ? '길이 확인 중' : formatClock(video.durationSec)}</span>
                    </span>
                    {isConverting(video) && (
                      <span className="progress" role="progressbar" aria-valuenow={progress} aria-valuemin={0} aria-valuemax={100}>
                        <span style={{ width: `${progress}%` }} />
                      </span>
                    )}
                  </button>
                  <button type="button" className="video-delete" aria-label={`${video.title} 삭제`} onClick={() => handleDeleteVideo(video.videoId)}>삭제</button>
                </li>
              )
            })}
          </ul>
        </aside>

        <section className="question-area">
          {selected && (
            <section ref={previewRef} className="panel preview-panel">
              <div className="panel-head"><strong className="ellipsis">미리보기 · {selected.title}</strong></div>
              {!selectedReady
                ? <p className="muted preview-empty">{selected.status === 'FAILED' ? '변환에 실패한 영상입니다.' : '변환이 끝나면 미리보기로 출제 위치를 고를 수 있습니다.'}</p>
                : preview?.hlsUrl
                  ? <>
                    <HlsPlayer key={selected.videoId} source={preview.hlsUrl} playback={null} controls seekTo={seekTo} onTimeUpdate={setCurrentSec} />
                    <div className="preview-bar">
                      <span>현재 위치 <b className="clock">{formatClock(currentSec)}</b></span>
                      <button type="button" className="small" onClick={() => setTriggerText(formatClock(currentSec))}>이 위치를 출제 위치로</button>
                    </div>
                  </>
                  : <p className="muted preview-empty">{previewError ?? '미리보기를 불러오는 중…'}</p>}
            </section>
          )}

          <form ref={formRef} className="panel question-form" onSubmit={handleSubmit}>
            <div className="panel-head">
              <strong>{editingId === null ? '문제 추가' : '문제 수정'}</strong>
              {editingId !== null && <span className="muted">수정할 때는 유형을 바꿀 수 없습니다.</span>}
            </div>
            <div className="form-grid">
              <label>유형
                <select value={type} disabled={editingId !== null} onChange={(e) => setType(e.target.value as QuestionType)}>
                  <option value="MCQ">객관식</option>
                  <option value="CODE">코드</option>
                  <option value="DRAWING">그림</option>
                </select>
              </label>
              <label className="span-3">제목<input value={title} onChange={(e) => setTitle(e.target.value)} /></label>
              <label>제한 시간(초)<input type="number" min={1} max={3600} value={timeLimitSec} onChange={(e) => setTimeLimitSec(Number(e.target.value))} /></label>
              <div className="field span-3">
                <label htmlFor={triggerId}>출제 위치 (선택)</label>
                <div className="time-input">
                  <input id={triggerId} inputMode="numeric" placeholder="분:초  예) 3:25" value={triggerText}
                    aria-invalid={triggerSec === null || triggerTooLate} onChange={(e) => setTriggerText(e.target.value)} />
                  <button type="button" className="small" disabled={!preview?.hlsUrl} onClick={() => setTriggerText(formatClock(currentSec))}>
                    현재 재생 위치 ({formatClock(currentSec)})
                  </button>
                  {triggerText && <button type="button" className="small ghost" onClick={() => setTriggerText('')}>지우기</button>}
                </div>
                <small className={triggerSec === null || triggerTooLate ? 'hint invalid' : 'hint muted'}>{triggerHint}</small>
              </div>
            </div>
            <label>내용<textarea rows={3} value={content} onChange={(e) => setContent(e.target.value)} /></label>

            {type === 'MCQ' && (
              <fieldset className="sub-section">
                <legend>보기 <small className="muted">· 정답 보기의 동그라미를 선택하세요</small></legend>
                {choices.map((choice, idx) => (
                  <div key={idx} className={`choice-line ${answerIndex === idx ? 'correct' : ''}`}>
                    <input type="radio" name="answer" aria-label={`보기 ${idx + 1} 정답`} checked={answerIndex === idx} onChange={() => setAnswerIndex(idx)} />
                    <input placeholder={`보기 ${idx + 1}`} value={choice}
                      onChange={(e) => setChoices((prev) => prev.map((c, i) => (i === idx ? e.target.value : c)))} />
                    {choices.length > 2 && <button type="button" className="small ghost" aria-label={`보기 ${idx + 1} 삭제`}
                      onClick={() => { setChoices((prev) => prev.filter((_, i) => i !== idx)); setAnswerIndex((prev) => prev === idx ? 0 : prev > idx ? prev - 1 : prev) }}>✕</button>}
                  </div>
                ))}
                {choices.length < 10 && <button type="button" className="small add" onClick={() => setChoices((prev) => [...prev, ''])}>+ 보기 추가</button>}
              </fieldset>
            )}

            {type === 'DRAWING' && (
              <label className="narrow">배점<input type="number" min={1} value={maxScore} onChange={(e) => setMaxScore(Number(e.target.value))} /></label>
            )}

            {type === 'CODE' && <>
              <fieldset className="sub-section">
                <legend>허용 언어</legend>
                <div className="check-group">
                  {(['PYTHON', 'C', 'JAVA'] as const).map((language) =>
                    <label key={language} className="check"><input type="checkbox" checked={languages.includes(language)} onChange={(e) => setLanguages((old) => e.target.checked ? [...old, language] : old.filter((item) => item !== language))} />{LANGUAGE_LABEL[language]}</label>,
                  )}
                </div>
              </fieldset>
              <fieldset className="sub-section">
                <legend>테스트 케이스 <small className="muted">· 공개 예제는 학생에게 보여집니다</small></legend>
                {testCases.map((testCase, index) => <div className="test-case-editor" key={index}>
                  <div className="test-case-head">
                    <b>#{index + 1}</b>
                    <label className="check"><input type="checkbox" checked={testCase.sample} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, sample: e.target.checked } : item))} />공개 예제</label>
                    {testCases.length > 1 && <button type="button" className="small ghost danger" onClick={() => setTestCases((old) => old.filter((_, i) => i !== index))}>삭제</button>}
                  </div>
                  <div className="test-case-io">
                    <label>테스트 입력 {index + 1}<textarea rows={3} value={testCase.input} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, input: e.target.value } : item))} /></label>
                    <label>기대 출력 {index + 1}<textarea rows={3} value={testCase.expectedOutput} onChange={(e) => setTestCases((old) => old.map((item, i) => i === index ? { ...item, expectedOutput: e.target.value } : item))} /></label>
                  </div>
                </div>)}
                {testCases.length < 50 && <button type="button" className="small add" onClick={() => setTestCases((old) => [...old, { input: '', expectedOutput: '', sample: false }])}>+ 테스트 케이스</button>}
              </fieldset>
            </>}

            {error && <p className="notice error">{error}</p>}
            <div className="form-actions">
              {editingId !== null && <button type="button" onClick={resetForm}>수정 취소</button>}
              <button type="submit" className="primary" disabled={!selected}>{editingId === null ? '등록' : '저장'}</button>
            </div>
          </form>

          <div className="panel">
            <div className="panel-head"><strong>등록된 문제 {questions.length}개</strong></div>
            {questions.length === 0 && <p className="muted empty">아직 등록된 문제가 없습니다.</p>}
            <ul className="question-list">
              {questions.map((q, i) => (
                <li key={q.questionId} className={editingId === q.questionId ? 'editing' : ''}>
                  <div className="q-head">
                    <span className={`badge type-${q.type.toLowerCase()}`}>{TYPE_LABEL[q.type]}</span>
                    <b className="q-title">{i + 1}. {q.title}</b>
                    {q.triggerSec != null
                      ? <button type="button" className="time-chip" title="미리보기에서 이 위치로 이동" onClick={() => jumpTo(q.triggerSec ?? 0)}>▶ {formatClock(q.triggerSec)}</button>
                      : <span className="time-chip none">위치 미지정</span>}
                    <span className="muted">제한 {q.timeLimitSec}초</span>
                    <span className="q-actions">
                      <button className="small" onClick={() => beginEdit(q)}>수정</button>
                      <button className="danger small" onClick={() => handleDelete(q.questionId)}>삭제</button>
                    </span>
                  </div>
                  {q.content && <p>{q.content}</p>}
                  {q.choices && (
                    <ol className="choices">
                      {q.choices.map((c, idx) => <li key={idx} className={idx === q.answerIndex ? 'answer' : ''}>{c}{idx === q.answerIndex && ' ✓'}</li>)}
                    </ol>
                  )}
                  {q.languages && <p className="muted">언어: {q.languages.map((l) => LANGUAGE_LABEL[l]).join(', ')} · 테스트케이스 {q.testCases?.length ?? 0}개 (공개 {q.testCases?.filter((t) => t.sample).length ?? 0}개)</p>}
                  {q.maxScore != null && <p className="muted">배점 {q.maxScore}점 · 교수 직접 채점</p>}
                </li>
              ))}
            </ul>
          </div>
        </section>
      </div>
    </div>
  )
}
