import { useEffect, useState } from 'react'
import type { FormEvent } from 'react'
import { createCourse, getActiveLiveSession, getLiveSession, getMyCourses, joinCourse } from '../api/api'
import CourseJoinPanel from '../components/CourseJoinPanel'
import StudentCourseList from '../components/StudentCourseList'
import StudentLivePanel from '../components/StudentLivePanel'
import type { ApiError, CourseResponse, LiveSessionSummary, User } from '../types'

interface Props { user: User; onOpenCourse: (course: CourseResponse) => void; onOpenQuestions?: (course: CourseResponse) => void; onOpenLive?: (courseId: number, sessionId: number) => void }

const today = () => new Intl.DateTimeFormat('ko-KR', {
  month: 'long', day: 'numeric', weekday: 'long',
}).format(new Date())

export default function CourseListPage({ user, onOpenCourse, onOpenQuestions, onOpenLive }: Props) {
  const [courses, setCourses] = useState<CourseResponse[]>([])
  const [liveSession, setLiveSession] = useState<LiveSessionSummary | null>(null)
  const [loading, setLoading] = useState(true)
  const [pending, setPending] = useState(false)
  const [joinCode, setJoinCode] = useState('')
  const [title, setTitle] = useState('')
  const [description, setDescription] = useState('')
  const [message, setMessage] = useState<{ kind: 'ok' | 'error'; text: string } | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const isProfessor = user.role === 'PROFESSOR'

  useEffect(() => {
    let alive = true
    getMyCourses().then(async (list) => {
      if (!alive) return
      setCourses(list)
      if (!isProfessor) setLiveSession(await getActiveLiveSession(list))
    }).catch((reason: ApiError) => {
      if (alive) setLoadError(reason.message)
    }).finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [isProfessor, user.userId])

  async function handleJoin(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (pending) return
    setPending(true)
    setMessage(null)
    try {
      const course = await joinCourse(joinCode)
      setCourses((previous) => previous.some(({ courseId }) => courseId === course.courseId) ? previous : [...previous, course])
      const latest = await getMyCourses()
      setCourses(latest)
      if (!isProfessor) setLiveSession(await getActiveLiveSession(latest))
      setJoinCode('')
      setMessage({ kind: 'ok', text: `'${course.title}' 수업에 참여했습니다.` })
    } catch (error) {
      const apiError = error as ApiError
      setMessage({ kind: 'error', text: `${apiError.httpStatus} · ${apiError.message}` })
    } finally {
      setPending(false)
    }
  }

  async function handleCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    try {
      const course = await createCourse(title, description)
      setCourses((previous) => [...previous, course])
      setTitle(''); setDescription('')
      setMessage({ kind: 'ok', text: `수업을 만들었습니다. 참여 코드: ${course.joinCode}` })
    } catch (error) {
      setMessage({ kind: 'error', text: (error as ApiError).message })
    }
  }

  if (loading) {
    return (
      <div className="page loading-shell" aria-busy="true" aria-label="수업 정보를 불러오는 중">
        <div className="loading-heading" />
        <div className="loading-panel"><span /><span /><span /></div>
      </div>
    )
  }

  if (loadError) return <div className="page"><p className="notice error" role="alert">{loadError}</p><button type="button" onClick={() => window.location.reload()}>다시 시도</button></div>

  async function handleEnter() {
    if (!liveSession) return
    if (onOpenLive) { onOpenLive(liveSession.courseId, liveSession.sessionId); return }
    try { await getLiveSession(liveSession.sessionId) } catch (reason) { setMessage({ kind: 'error', text: (reason as ApiError).message }) }
  }

  if (isProfessor) {
    return (
      <div className="page professor-page">
        <div className="page-head"><div><h1>내 수업</h1><p className="muted">내가 개설한 수업입니다. 수업 상세에서 참여 학생을 확인하세요.</p></div></div>
        <form className="panel inline-form" onSubmit={handleCreate}>
          <strong>새 수업 만들기</strong>
          <input aria-label="수업 이름" placeholder="수업 이름" value={title} onChange={(event) => setTitle(event.target.value)} />
          <input aria-label="수업 설명" placeholder="설명 (선택)" value={description} onChange={(event) => setDescription(event.target.value)} />
          <button type="submit" className="primary">만들기</button>
        </form>
        {message && <p id="page-status" role="status" aria-live="polite" className={`notice ${message.kind}`}>{message.text}</p>}
        <div className="card-grid">
          {courses.map((course) => (
            <article key={course.courseId} className="card">
              <h2>{course.title}</h2><p className="muted">{course.description ?? '설명 없음'}</p>
              <dl><div><dt>교수</dt><dd>{course.professorName}</dd></div><div><dt>참여 코드</dt><dd className="join-code">{course.joinCode}</dd></div></dl>
              <div className="card-actions"><button type="button" onClick={() => onOpenCourse(course)}>수업 상세</button><button type="button" className="primary" onClick={() => (onOpenQuestions ?? onOpenCourse)(course)}>문제 관리</button></div>
            </article>
          ))}
          {courses.length === 0 && <p className="muted">아직 수업이 없습니다.</p>}
        </div>
      </div>
    )
  }

  const activeCourse = courses.find((course) => course.courseId === liveSession?.courseId) ?? null
  return (
    <div className="page student-home">
      <header className="student-greeting">
        <p>{today()}</p><h1>안녕하세요, {user.name}님</h1><span>오늘 수업 흐름을 확인하세요.</span>
      </header>
      <div className="student-home-grid">
        <div className="student-home-main">
          {courses.length === 0 ? (
            <section className="first-course-state" aria-labelledby="first-course-heading">
              <h2 id="first-course-heading">첫 수업에 참여해 보세요</h2>
              <p>교수님께 받은 6자리 참여 코드를 입력하면 오늘의 수업 흐름이 이곳에 표시됩니다.</p>
            </section>
          ) : (
            <>
              <StudentLivePanel session={liveSession} course={activeCourse}
                onEnter={handleEnter}
                onDetails={() => { if (activeCourse) onOpenCourse(activeCourse) }} />
              <StudentCourseList courses={courses} activeCourseId={liveSession?.courseId} onOpenCourse={onOpenCourse} />
            </>
          )}
        </div>
        <div className="student-home-support">
          <CourseJoinPanel value={joinCode} pending={pending} messageId={message ? 'page-status' : undefined}
            onChange={setJoinCode} onSubmit={handleJoin} />
          {message && <p id="page-status" role="status" aria-live="polite" className={`notice ${message.kind}`}>{message.text}</p>}
        </div>
      </div>
    </div>
  )
}
