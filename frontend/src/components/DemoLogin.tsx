import { useEffect, useState } from 'react'
import { getDemoLoginEnabled } from '../api/auth'

interface Props { onLogin: (role: 'PROFESSOR' | 'STUDENT') => void; disabled: boolean }

/** 시연용 로그인 버튼 (서버에서 켜져 있을 때만 보인다) */
export default function DemoLogin({ onLogin, disabled }: Props) {
  const [enabled, setEnabled] = useState(false)

  useEffect(() => {
    let alive = true
    getDemoLoginEnabled().then((value) => { if (alive) setEnabled(value) }).catch(() => {})
    return () => { alive = false }
  }, [])

  if (!enabled) return null
  return <div className="demo-login" role="group" aria-label="시연용 로그인">
    <p className="muted">시연용 로그인</p>
    <div className="card-actions">
      <button type="button" disabled={disabled} onClick={() => onLogin('PROFESSOR')}>교수로 로그인</button>
      <button type="button" disabled={disabled} onClick={() => onLogin('STUDENT')}>학생으로 로그인</button>
    </div>
  </div>
}
