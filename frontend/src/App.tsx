import { useEffect, useState } from 'react'
import { getCourse } from './api/mockApi'
import { mockUsers } from './mocks/data'
import CourseDetailPage from './pages/CourseDetailPage'
import CourseListPage from './pages/CourseListPage'
import QuestionManagePage from './pages/QuestionManagePage'
import type { ApiError, CourseResponse, Role, User } from './types'

type Route = { page: 'courses' } | { page: 'detail' | 'questions'; courseId: number }

function parseRoute(): Route {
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
    getCourse(user, route.courseId)
      .then((found) => { if (alive) { setCourse(found); setError(null) } })
      .catch((reason: ApiError) => { if (alive) { setCourse(null); setError(reason.message) } })
    return () => { alive = false }
  }, [route.courseId, user])

  if (error) return <div className="page"><button type="button" className="link" onClick={onBack}>← 내 수업</button><p className="notice error" role="alert">{error}</p></div>
  if (!course) return <div className="page" role="status">수업을 불러오는 중입니다.</div>
  if (route.page === 'questions' && user.role === 'PROFESSOR') {
    return <QuestionManagePage course={course} onBack={() => { window.location.hash = `#/courses/${course.courseId}` }} />
  }
  return <CourseDetailPage course={course} user={user} onBack={onBack}
    onManageQuestions={() => { window.location.hash = `#/courses/${course.courseId}/questions` }} />
}

export default function App() {
  const initialRole = new URLSearchParams(window.location.search).get('role') === 'STUDENT' ? 'STUDENT' : 'PROFESSOR'
  const [role, setRole] = useState<Role>(initialRole)
  const [route, setRoute] = useState<Route>(parseRoute)
  const user = mockUsers[role]

  useEffect(() => {
    const onHash = () => setRoute(parseRoute())
    window.addEventListener('hashchange', onHash)
    return () => window.removeEventListener('hashchange', onHash)
  }, [])

  const openCourse = (course: CourseResponse) => { window.location.hash = `#/courses/${course.courseId}` }
  const openQuestions = (course: CourseResponse) => { window.location.hash = `#/courses/${course.courseId}/questions` }
  const goHome = () => { window.location.hash = '#/courses' }

  return (
    <>
      <header className="topbar">
        <span className="logo">Quiz<b>Live</b></span>
        <div className="role-switch" role="group" aria-label="화면 역할 미리보기">
          {(['PROFESSOR', 'STUDENT'] as const).map((r) => (
            <button key={r} className={role === r ? 'active' : ''} onClick={() => { setRole(r); goHome() }}>
              {r === 'PROFESSOR' ? '교수' : '학생'}
            </button>
          ))}
        </div>
        <span className="preview-label">개발 미리보기</span>
        <span className="user">{user.name} 님</span>
      </header>
      <main>
        {route.page === 'courses'
          ? <CourseListPage key={role} user={user} onOpenCourse={openCourse} onOpenQuestions={openQuestions} />
          : <CourseRoutePage key={`${role}-${route.courseId}`} route={route} user={user} onBack={goHome} />}
      </main>
    </>
  )
}
