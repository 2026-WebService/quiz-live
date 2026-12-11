import { useEffect, useState } from 'react'
import { createLiveSession, createVodSession, getCourseMembers, getLiveSessions, getVideos } from '../api/api'
import { formatDeadline, SESSION_STATUS_LABEL, VOD_STATUS_LABEL } from '../format'
import type { ApiError, CourseMemberResponse, CourseResponse, LiveSessionSummary, User, VideoSummary } from '../types'

interface Props {
  course: CourseResponse
  user: User
  onBack: () => void
  onManageQuestions: () => void
  onOpenLive: (sessionId: number) => void
  onOpenVod: (sessionId: number) => void
  onOpenReplay: (sessionId: number) => void
}

export default function CourseDetailPage({ course, user, onBack, onManageQuestions, onOpenLive, onOpenVod, onOpenReplay }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [members, setMembers] = useState<CourseMemberResponse[]>([])
  const [loading, setLoading] = useState(isProfessor)
  const [error, setError] = useState<string | null>(null)
  const [sessions, setSessions] = useState<LiveSessionSummary[]>([])
  const [videos, setVideos] = useState<VideoSummary[]>([])
  const [selectedVideoId, setSelectedVideoId] = useState('')
  const [creating, setCreating] = useState(false)
  const [vodVideoId, setVodVideoId] = useState('')
  const [vodFrom, setVodFrom] = useState('')
  const [vodUntil, setVodUntil] = useState('')
  const [creatingVod, setCreatingVod] = useState(false)

  useEffect(() => {
    if (!isProfessor) return
    let alive = true
    getCourseMembers(course.courseId)
      .then((list) => { if (alive) setMembers(list) })
      .catch((reason: ApiError) => { if (alive) setError(reason.message) })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [course.courseId, isProfessor])

  useEffect(() => {
    getLiveSessions(course.courseId)
      .then((list) => setSessions([...list].sort((a, b) => b.createdAt.localeCompare(a.createdAt))))
      .catch((reason: ApiError) => setError(reason.message))
    if (isProfessor) getVideos(course.courseId).then(setVideos).catch((reason: ApiError) => setError(reason.message))
  }, [course.courseId, isProfessor])

  useEffect(() => {
    if (!isProfessor || !videos.some((video) => video.status === 'PENDING' || video.status === 'TRANSCODING')) return
    const timer = window.setInterval(() => {
      void getVideos(course.courseId).then(setVideos).catch((reason: ApiError) => setError(reason.message))
    }, 3000)
    return () => window.clearInterval(timer)
  }, [course.courseId, isProfessor, videos])

  async function handleCreateLive() {
    if (!selectedVideoId || creating) return
    setCreating(true); setError(null)
    try {
      const session = await createLiveSession(Number(selectedVideoId))
      setSessions((previous) => [session, ...previous])
      onOpenLive(session.sessionId)
    } catch (reason) { setError((reason as ApiError).message) }
    finally { setCreating(false) }
  }

  async function handleCreateVod() {
    if (!vodVideoId || creatingVod) return
    const until = vodUntil ? new Date(vodUntil) : null
    const from = vodFrom ? new Date(vodFrom) : null
    if (!until || Number.isNaN(until.getTime())) { setError('수강 종료 일시를 입력해 주세요.'); return }
    if (until.getTime() <= Date.now()) { setError('수강 종료 일시는 지금보다 뒤여야 합니다.'); return }
    if (from && from.getTime() >= until.getTime()) { setError('수강 시작 일시는 종료 일시보다 앞이어야 합니다.'); return }
    setCreatingVod(true); setError(null)
    try {
      const session = await createVodSession(Number(vodVideoId), until.toISOString(), from && from.getTime() > Date.now() ? from.toISOString() : undefined)
      setSessions((previous) => [session, ...previous])
      setVodVideoId(''); setVodFrom(''); setVodUntil('')
    } catch (reason) { setError((reason as ApiError).message) }
    finally { setCreatingVod(false) }
  }

  const liveSessions = sessions.filter((session) => session.mode !== 'VOD')
  const vodSessions = sessions.filter((session) => session.mode === 'VOD')
  const readyVideos = videos.filter((video) => video.status === 'READY')

  return (
    <div className="page course-detail">
      <div className="page-head">
        <button type="button" className="link" onClick={onBack}>← 내 수업</button>
        <h1>{course.title}</h1>
        <p className="muted">{course.description ?? '수업 설명이 없습니다.'}</p>
      </div>
      <section className="panel course-facts" aria-label="수업 정보">
        <dl>
          <div><dt>담당 교수</dt><dd>{course.professorName}</dd></div>
          {isProfessor && <div><dt>참여 코드</dt><dd className="join-code">{course.joinCode}</dd></div>}
        </dl>
        {isProfessor && <button type="button" className="primary" onClick={onManageQuestions}>문제 관리</button>}
      </section>
      {error && !isProfessor && <p className="notice error" role="alert">{error}</p>}
      <section className="panel course-sessions"><h2>라이브 수업</h2>
        {isProfessor && <div className="live-create">
          <select aria-label="라이브 영상" value={selectedVideoId} onChange={(event) => setSelectedVideoId(event.target.value)}>
            <option value="">라이브로 진행할 영상 선택</option>{readyVideos.map((video) => <option key={video.videoId} value={video.videoId}>{video.title}</option>)}
          </select><button className="primary" disabled={!selectedVideoId || creating} onClick={() => void handleCreateLive()}>{creating ? '만드는 중…' : '라이브 방 만들기'}</button>
        </div>}
        {isProfessor && videos.length > 0 && !videos.some((video) => video.status === 'READY') && <p className="muted">변환이 끝난 영상이 없습니다. 문제 관리에서 영상을 올려 주세요.</p>}
        {liveSessions.length === 0 && <p className="muted">아직 라이브 수업이 없습니다.</p>}
        <ul>{liveSessions.map((session) => <li key={session.sessionId} className="session-row">
          <div className="session-info">
            <strong className="ellipsis" title={session.videoTitle}>{session.videoTitle}</strong>
            <span className="muted">{new Date(session.startedAt ?? session.createdAt).toLocaleString('ko-KR', { dateStyle: 'medium', timeStyle: 'short' })}</span>
          </div>
          <span className={`session-status status-${session.status.toLowerCase()}`}>{SESSION_STATUS_LABEL[session.status]}</span>
          <button className={session.status === 'ENDED' ? '' : 'primary'} onClick={() => session.status === 'ENDED' ? onOpenReplay(session.sessionId) : onOpenLive(session.sessionId)}>{session.status === 'ENDED' ? '다시보기' : '입장'}</button>
        </li>)}</ul>
      </section>
      <section className="panel course-sessions vod-sessions"><h2>영상 수강</h2>
        <p className="muted">정해진 기간 동안 학생이 각자 영상을 보고, 영상 속 출제 위치에서 문제가 자동으로 나옵니다.</p>
        {isProfessor && <form className="vod-create" onSubmit={(event) => { event.preventDefault(); void handleCreateVod() }}>
          <select aria-label="수강 영상" value={vodVideoId} onChange={(event) => setVodVideoId(event.target.value)}>
            <option value="">수강으로 열 영상 선택</option>{readyVideos.map((video) => <option key={video.videoId} value={video.videoId}>{video.title}</option>)}
          </select>
          <label>수강 시작 <small className="muted">(비우면 바로)</small><input type="datetime-local" value={vodFrom} onChange={(event) => setVodFrom(event.target.value)} /></label>
          <label>수강 종료<input type="datetime-local" value={vodUntil} onChange={(event) => setVodUntil(event.target.value)} /></label>
          <button className="primary" disabled={!vodVideoId || !vodUntil || creatingVod}>{creatingVod ? '여는 중…' : '영상 수강 열기'}</button>
          <small className="muted vod-hint">열 때 영상에 등록된 문제(출제 위치가 있는 것)가 퀴즈로 고정됩니다. 이후 추가한 문제는 이번 수강에 나오지 않습니다.</small>
        </form>}
        {vodSessions.length === 0 && <p className="muted">아직 열린 영상 수강이 없습니다.</p>}
        <ul>{vodSessions.map((session) => <li key={session.sessionId} className="session-row">
          <div className="session-info">
            <strong className="ellipsis" title={session.videoTitle}>{session.videoTitle}</strong>
            <span className="muted">{session.status === 'WAITING' && session.scheduledStartAt ? `${formatDeadline(session.scheduledStartAt)} 시작 · ` : ''}{session.availableUntil ? `${formatDeadline(session.availableUntil)}까지` : ''}</span>
          </div>
          <span className={`session-status status-${session.status.toLowerCase()}`}>{VOD_STATUS_LABEL[session.status]}</span>
          {isProfessor
            ? <button onClick={() => onOpenVod(session.sessionId)}>결과 보기</button>
            : session.status === 'ENDED'
              ? <button onClick={() => onOpenReplay(session.sessionId)}>다시보기</button>
              : <button className="primary" disabled={session.status === 'WAITING'} onClick={() => onOpenVod(session.sessionId)}>{session.status === 'WAITING' ? '시작 전' : '수강하기'}</button>}
        </li>)}</ul>
      </section>
      {isProfessor && <section className="panel course-members" aria-labelledby="course-members-heading">
        <h2 id="course-members-heading">참여 학생 {loading ? '' : `${members.length}명`}</h2>
        {loading && <p className="muted" role="status">참여 학생을 불러오는 중입니다.</p>}
        {error && <p className="notice error" role="alert">{error}</p>}
        {!loading && !error && members.length === 0 && <p className="muted">아직 참여한 학생이 없습니다. 참여 코드를 공유해 주세요.</p>}
        {!loading && !error && members.length > 0 && <ul>
          {members.map((member) => <li key={member.studentId}>
            <strong>{member.name}</strong>
            <span className="muted">{new Intl.DateTimeFormat('ko-KR', { dateStyle: 'medium', timeZone: 'Asia/Seoul' }).format(new Date(member.joinedAt))} 참여</span>
          </li>)}
        </ul>}
      </section>}
    </div>
  )
}
