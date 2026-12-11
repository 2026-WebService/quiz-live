import type { CourseResponse } from '../types'

interface StudentCourseListProps { courses: CourseResponse[]; activeCourseId?: number; onOpenCourse: (course: CourseResponse) => void }

export default function StudentCourseList({ courses, activeCourseId, onOpenCourse }: StudentCourseListProps) {
  const remaining = courses.filter((course) => course.courseId !== activeCourseId)
  return (
    <section className="student-courses" aria-labelledby="student-courses-heading">
      <div className="section-heading">
        <h2 id="student-courses-heading">참여 중인 다른 수업</h2><span>{remaining.length}개</span>
      </div>
      {remaining.length === 0 ? <p className="course-list-empty">표시할 다른 수업이 없습니다.</p> : (
        <ul className="course-rows">
          {remaining.map((course) => (
            <li key={course.courseId}><article>
              <div><h3>{course.title}</h3><p>{course.professorName} 교수</p></div>
              <p className="course-schedule">{course.description ?? '설명 없음'}</p>
              <button type="button" className="link" onClick={() => onOpenCourse(course)}>수업 상세</button>
            </article></li>
          ))}
        </ul>
      )}
    </section>
  )
}
