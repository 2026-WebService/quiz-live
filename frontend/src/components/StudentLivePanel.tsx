import type { CourseResponse, LiveSessionSummary } from '../types'

interface StudentLivePanelProps {
  session: LiveSessionSummary | null
  course: CourseResponse | null
  onEnter: () => void
  onDetails: () => void
}

function formatTime(value: string) {
  return new Intl.DateTimeFormat('ko-KR', {
    hour: '2-digit', minute: '2-digit', hour12: false, timeZone: 'Asia/Seoul',
  }).format(new Date(value))
}

export default function StudentLivePanel({ session, course, onEnter, onDetails }: StudentLivePanelProps) {
  if (!session || !course) {
    return (
      <section className="live-panel live-panel-empty" aria-labelledby="live-heading">
        <div>
          <h2 id="live-heading">현재 진행 중인 라이브 수업이 없습니다</h2>
          <p>참여 중인 다른 수업을 확인하거나 새 수업 코드를 등록해 주세요.</p>
        </div>
      </section>
    )
  }

  return (
    <section className="live-panel" aria-labelledby="live-course-title">
      <div className="live-time-rail" aria-hidden="true">
        <span>{formatTime(session.startsAt)}</span><i /><span>{formatTime(session.endsAt)}</span>
      </div>
      <div className="live-copy">
        <p className="live-state"><span aria-hidden="true" /> LIVE · 지금 진행 중</p>
        <h2 id="live-course-title">{course.title}</h2>
        <p className="live-meta">{course.professorName} 교수 · {formatTime(session.startsAt)}–{formatTime(session.endsAt)}</p>
      </div>
      <div className="live-action">
        <button type="button" className="primary live-enter" onClick={onEnter}>라이브 방 입장</button>
        <button type="button" className="link" onClick={onDetails}>진행 중인 수업 상세</button>
        <p>입장 전 연결 상태를 확인합니다.</p>
      </div>
    </section>
  )
}
