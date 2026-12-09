import { useEffect, useRef, useState } from 'react'

interface GoogleAccounts {
  id: {
    initialize: (options: { client_id: string; callback: (response: { credential: string }) => void }) => void
    renderButton: (element: HTMLElement, options: { theme: string; size: string; text: string }) => void
  }
}
declare global { interface Window { google?: { accounts: GoogleAccounts } } }

export default function GoogleLoginButton({ onCredential, disabled }: { onCredential: (token: string) => void; disabled: boolean }) {
  const button = useRef<HTMLDivElement>(null)
  const onCredentialRef = useRef(onCredential)
  const [error, setError] = useState<string | null>(null)
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID

  useEffect(() => { onCredentialRef.current = onCredential }, [onCredential])

  useEffect(() => {
    if (!clientId) return
    function render() {
      if (!button.current || !window.google) return
      window.google.accounts.id.initialize({ client_id: clientId, callback: ({ credential }) => onCredentialRef.current(credential) })
      button.current.replaceChildren()
      window.google.accounts.id.renderButton(button.current, { theme: 'outline', size: 'large', text: 'signin_with' })
    }
    if (window.google) { render(); return }
    const script = document.createElement('script')
    script.src = 'https://accounts.google.com/gsi/client'
    script.async = true
    script.onload = render
    script.onerror = () => setError('Google 로그인 화면을 불러오지 못했습니다.')
    document.head.appendChild(script)
    return () => { script.remove() }
  }, [clientId])

  if (!clientId) return <p className="notice error">VITE_GOOGLE_CLIENT_ID 설정이 필요합니다.</p>
  return <><div ref={button} aria-label="Google 로그인" aria-disabled={disabled} />{error && <p className="notice error">{error}</p>}</>
}
