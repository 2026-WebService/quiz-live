import type { FormEvent } from 'react'

interface CourseJoinPanelProps {
  value: string
  pending: boolean
  messageId?: string
  onChange: (value: string) => void
  onSubmit: (event: FormEvent<HTMLFormElement>) => void
}

export default function CourseJoinPanel({ value, pending, messageId, onChange, onSubmit }: CourseJoinPanelProps) {
  return (
    <section className="join-panel" aria-labelledby="join-heading">
      <div className="join-panel-copy">
        <h2 id="join-heading">새 수업 참여</h2>
        <p>교수님께 받은 코드를 입력하세요.</p>
      </div>
      <form className="join-form" onSubmit={onSubmit}>
        <label htmlFor="join-code">참여 코드 6자리</label>
        <div className="join-controls">
          <input id="join-code" className="code-input" placeholder="참여 코드 6자리" maxLength={6}
            autoComplete="off" value={value} aria-describedby={messageId}
            onChange={(event) => onChange(event.target.value.toUpperCase())} />
          <button type="submit" className="primary" disabled={pending}>{pending ? '확인 중…' : '참여하기'}</button>
        </div>
      </form>
    </section>
  )
}
