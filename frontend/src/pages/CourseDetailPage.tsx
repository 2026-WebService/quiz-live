import { useEffect, useState } from 'react'
import { createLiveSession, getCourseMembers, getLiveSessions, getVideos } from '../api/api'
import type { ApiError, CourseMemberResponse, CourseResponse, LiveSessionSummary, User, VideoSummary } from '../types'

interface Props {
  course: CourseResponse
  user: User
  onBack: () => void
  onManageQuestions: () => void
  onOpenLive: (sessionId: number) => void
  onOpenReplay: (sessionId: number) => void
}

export default function CourseDetailPage({ course, user, onBack, onManageQuestions, onOpenLive, onOpenReplay }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [members, setMembers] = useState<CourseMemberResponse[]>([])
  const [loading, setLoading] = useState(isProfessor)
  const [error, setError] = useState<string | null>(null)
  const [sessions, setSessions] = useState<LiveSessionSummary[]>([])
  const [videos, setVideos] = useState<VideoSummary[]>([])
  const [selectedVideoId, setSelectedVideoId] = useState('')
  const [creating, setCreating] = useState(false)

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
    getLiveSessions(course.courseId).then(setSessions).catch((reason: ApiError) => setError(reason.message))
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
      <section className="panel course-sessions"><h2>라이브 수업</h2>
        {isProfessor && <div className="row">
          <select aria-label="라이브 영상" value={selectedVideoId} onChange={(event) => setSelectedVideoId(event.target.value)}>
            <option value="">영상 선택</option>{videos.filter((video) => video.status === 'READY').map((video) => <option key={video.videoId} value={video.videoId}>{video.title}</option>)}
          </select><button className="primary" disabled={!selectedVideoId || creating} onClick={() => void handleCreateLive()}>라이브 방 만들기</button>
        </div>}
        {sessions.length === 0 && <p className="muted">아직 라이브 수업이 없습니다.</p>}
        <ul>{sessions.map((session) => <li key={session.sessionId} className="session-row">
          <span>{session.videoTitle} · {session.status}</span>
          <button onClick={() => session.status === 'ENDED' ? onOpenReplay(session.sessionId) : onOpenLive(session.sessionId)}>{session.status === 'ENDED' ? '다시보기' : '입장'}</button>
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
