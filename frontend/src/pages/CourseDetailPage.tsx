import { useEffect, useState } from 'react'
import { getCourseMembers } from '../api/mockApi'
import type { ApiError, CourseMemberResponse, CourseResponse, User } from '../types'

interface Props {
  course: CourseResponse
  user: User
  onBack: () => void
  onManageQuestions: () => void
}

export default function CourseDetailPage({ course, user, onBack, onManageQuestions }: Props) {
  const isProfessor = user.role === 'PROFESSOR'
  const [members, setMembers] = useState<CourseMemberResponse[]>([])
  const [loading, setLoading] = useState(isProfessor)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!isProfessor) return
    let alive = true
    getCourseMembers(user, course.courseId)
      .then((list) => { if (alive) setMembers(list) })
      .catch((reason: ApiError) => { if (alive) setError(reason.message) })
      .finally(() => { if (alive) setLoading(false) })
    return () => { alive = false }
  }, [course.courseId, isProfessor, user])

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
