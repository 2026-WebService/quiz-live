import { lazy, Suspense, useEffect, useState } from 'react'
import { getCourse } from './api/api'
import { getMe, loginAsDemo, loginWithGoogle, logout, selectRole } from './api/auth'
import { getTokens } from './api/client'
import DemoLogin from './components/DemoLogin'
import GoogleLoginButton from './components/GoogleLoginButton'
import CourseDetailPage from './pages/CourseDetailPage'
import CourseListPage from './pages/CourseListPage'
import QuestionManagePage from './pages/QuestionManagePage'
import type { ApiError, CourseResponse, Role, User } from './types'

const LiveSessionPage = lazy(() => import('./pages/LiveSessionPage'))
const VodPage = lazy(() => import('./pages/VodPage'))
const ReplayPage = lazy(() => import('./pages/ReplayPage'))

type Route = { page: 'courses' } | { page: 'detail' | 'questions'; courseId: number } | { page: 'live' | 'replay' | 'vod'; courseId: number; sessionId: number }

function parseRoute(): Route {
  const sessionMatch = window.location.hash.match(/^#\/courses\/(\d+)\/(live|replay|vod)\/(\d+)$/)
  if (sessionMatch) return { page: sessionMatch[2] as 'live' | 'replay' | 'vod', courseId: Number(sessionMatch[1]), sessionId: Number(sessionMatch[3]) }
  const questionMatch = window.location.hash.match(/^#\/courses\/(\d+)\/questions$/)
  if (questionMatch) return { page: 'questions', courseId: Number(questionMatch[1]) }
  const detailMatch = window.location.hash.match(/^#\/courses\/(\d+)$/)
  if (detailMatch) return { page: 'detail', courseId: Number(detailMatch[1]) }
  return { page: 'courses' }
}

function CourseRoutePage({ route, user, onBack }: { route: Extract<Route, { courseId: number }>; user: User; onBack: () => void }) {
  const [course, setCourse] = useState<CourseResponse | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let alive = true
    getCourse(route.courseId)
      .then((found) => { if (alive) { setCourse(found); setError(null) } })
      .catch((reason: ApiError) => { if (alive) { setCourse(null); setError(reason.message) } })
    return () => { alive = false }
  }, [route.courseId])

  if (error) return <div className="page"><button type="button" className="link" onClick={onBack}>← 내 수업</button><p className="notice error" role="alert">{error}</p></div>
  if (!course) return <div className="page" role="status">수업을 불러오는 중입니다.</div>
  if (route.page === 'questions' && user.role === 'PROFESSOR') {
    return <QuestionManagePage course={course} onBack={() => { window.location.hash = `#/courses/${course.courseId}` }} />
  }
  if (route.page === 'live') return <Suspense fallback={<div className="page" role="status">라이브 화면을 불러오는 중입니다.</div>}><LiveSessionPage course={course} sessionId={route.sessionId} user={user}
    onBack={() => { window.location.hash = `#/courses/${course.courseId}` }} onReplay={() => { window.location.hash = `#/courses/${course.courseId}/replay/${route.sessionId}` }} /></Suspense>
  if (route.page === 'vod') return <Suspense fallback={<div className="page" role="status">영상 수강을 불러오는 중입니다.</div>}><VodPage course={course} sessionId={route.sessionId} user={user}
    onBack={() => { window.location.hash = `#/courses/${course.courseId}` }} onReplay={() => { window.location.hash = `#/courses/${course.courseId}/replay/${route.sessionId}` }} /></Suspense>
  if (route.page === 'replay') return <Suspense fallback={<div className="page" role="status">다시보기를 불러오는 중입니다.</div>}><ReplayPage sessionId={route.sessionId} user={user} onBack={() => { window.location.hash = `#/courses/${course.courseId}` }} /></Suspense>
  return <CourseDetailPage course={course} user={user} onBack={onBack}
    onManageQuestions={() => { window.location.hash = `#/courses/${course.courseId}/questions` }}
    onOpenLive={(sessionId) => { window.location.hash = `#/courses/${course.courseId}/live/${sessionId}` }}
    onOpenVod={(sessionId) => { window.location.hash = `#/courses/${course.courseId}/vod/${sessionId}` }}
    onOpenReplay={(sessionId) => { window.location.hash = `#/courses/${course.courseId}/replay/${sessionId}` }} />
}

export default function App() {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(() => Boolean(getTokens()))
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [route, setRoute] = useState<Route>(parseRoute)

  useEffect(() => {
    const onHash = () => setRoute(parseRoute())
    const onAuth = () => { if (!getTokens()) setUser(null) }
    window.addEventListener('hashchange', onHash)
    window.addEventListener('quiz-live:auth-changed', onAuth)
    if (getTokens()) {
      getMe().then(setUser).catch((reason: ApiError) => setError(reason.message)).finally(() => setLoading(false))
    }
    return () => {
      window.removeEventListener('hashchange', onHash)
      window.removeEventListener('quiz-live:auth-changed', onAuth)
    }
  }, [])

  async function handleGoogle(idToken: string) {
    setPending(true); setError(null)
    try {
      await loginWithGoogle(idToken)
      setUser(await getMe())
    } catch (reason) {
      setError((reason as ApiError).message || '로그인에 실패했습니다.')
    } finally { setPending(false) }
  }

  async function handleDemo(role: 'PROFESSOR' | 'STUDENT') {
    setPending(true); setError(null)
    try {
      await loginAsDemo(role)
      setUser(await getMe())
    } catch (reason) {
      setError((reason as ApiError).message || '시연용 로그인에 실패했습니다.')
    } finally { setPending(false) }
  }

  async function handleRole(role: Role) {
    setPending(true); setError(null)
    try {
      await selectRole(role)
      setUser(await getMe())
    } catch (reason) {
      setError((reason as ApiError).message || '역할을 선택하지 못했습니다.')
    } finally { setPending(false) }
  }

  async function handleLogout() {
    try { await logout() } catch { /* 로컬 세션은 logout()에서 항상 정리한다. */ }
    setUser(null)
    window.location.hash = '#/courses'
  }

  const openCourse = (course: CourseResponse) => { window.location.hash = `#/courses/${course.courseId}` }
  const openQuestions = (course: CourseResponse) => { window.location.hash = `#/courses/${course.courseId}/questions` }
  const goHome = () => { window.location.hash = '#/courses' }

  if (loading) return <main className="page" role="status">로그인 상태를 확인하는 중입니다.</main>
  if (!user) return <main className="page auth-page"><section className="panel auth-panel">
    <h1>로그인</h1><p>Google 계정으로 로그인해 수업에 참여하세요.</p>
    <GoogleLoginButton onCredential={handleGoogle} disabled={pending} />
    <DemoLogin onLogin={handleDemo} disabled={pending} />
    {error && <p className="notice error" role="alert">{error}</p>}
  </section></main>
  if (user.role === 'NOT_REGISTERED') return <main className="page auth-page"><section className="panel auth-panel">
    <h1>역할 선택</h1><p>사용할 역할을 선택하세요.</p>
    <div className="card-actions"><button disabled={pending} onClick={() => handleRole('PROFESSOR')}>교수</button><button disabled={pending} onClick={() => handleRole('STUDENT')}>학생</button></div>
    {error && <p className="notice error" role="alert">{error}</p>}
  </section></main>
  if (user.role === 'ADMIN') return <main className="page"><p>관리자 화면은 준비되지 않았습니다.</p><button onClick={handleLogout}>로그아웃</button></main>

  return <>
    <header className="topbar">
      <span className="logo">Quiz<b>Live</b></span>
      <span className="user">{user.name || user.email} 님</span>
      <button type="button" className="topbar-logout" onClick={handleLogout}>로그아웃</button>
    </header>
    <main>
      {route.page === 'courses'
        ? <CourseListPage user={user} onOpenCourse={openCourse} onOpenQuestions={openQuestions}
            onOpenLive={(courseId, sessionId) => { window.location.hash = `#/courses/${courseId}/live/${sessionId}` }} />
        : <CourseRoutePage key={route.courseId} route={route} user={user} onBack={goHome} />}
    </main>
  </>
}
