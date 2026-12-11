import { useEffect, useRef, useState } from 'react'
import Hls from 'hls.js'
import { apiUrl, getTokens, request } from '../api/client'
import type { Playback } from '../types'

interface Props {
  source: string | null
  playback: Playback | null
  serverTime?: string
  controls?: boolean
  onControl?: (action: 'PLAY' | 'PAUSE' | 'SEEK', positionSec: number) => void
  seekTo?: { positionSec: number; key: number }
  onTimeUpdate?: (positionSec: number) => void
  // 화면에서 재생·일시정지를 시키는 명령 (key가 바뀔 때마다 한 번 실행)
  command?: { action: 'PLAY' | 'PAUSE'; key: number }
}

export default function HlsPlayer({ source, playback, serverTime, controls = false, onControl, seekTo, onTimeUpdate, command }: Props) {
  const videoRef = useRef<HTMLVideoElement>(null)
  const applying = useRef(false)
  const [needsGesture, setNeedsGesture] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    const video = videoRef.current
    if (!video || !source) return
    setError(null)
    const url = new URL(source, new URL(apiUrl('/'), window.location.origin).origin).href
    if (Hls.isSupported()) {
      let disposed = false
      let authRetrying = false
      let authRetries = 0
      const hls = new Hls({ xhrSetup: (xhr) => {
        const accessToken = getTokens()?.accessToken
        if (accessToken) xhr.setRequestHeader('Authorization', `Bearer ${accessToken}`)
      } })
      hls.loadSource(url)
      hls.attachMedia(video)
      hls.on(Hls.Events.FRAG_LOADED, () => { if (!authRetrying) { authRetries = 0; setError(null) } })
      hls.on(Hls.Events.ERROR, (_event, data) => {
        if (data.response?.code === 401 && authRetries < 1 && !authRetrying) {
          authRetrying = true
          authRetries++
          const resumeAt = video.currentTime
          const wasPlaying = !video.paused
          void request('/users/me').then(() => {
            if (disposed) return
            hls.once(Hls.Events.MANIFEST_PARSED, () => {
              video.currentTime = resumeAt
              if (wasPlaying) void video.play().catch(() => setNeedsGesture(true))
            })
            hls.loadSource(url)
          }).catch(() => {
            if (!disposed) setError('영상 인증이 만료됐습니다. 다시 로그인해 주세요.')
          }).finally(() => { authRetrying = false })
          return
        }
        if (data.fatal && !authRetrying) setError('영상을 불러오지 못했습니다. 네트워크 연결과 로그인 상태를 확인해 주세요.')
      })
      return () => { disposed = true; hls.destroy(); video.removeAttribute('src'); video.load() }
    }
    if (video.canPlayType('application/vnd.apple.mpegurl')) {
      setError('이 브라우저의 기본 HLS 재생은 인증된 영상에 접근할 수 없습니다. Chrome 또는 Edge에서 열어 주세요.')
      return
    }
    setError('이 브라우저에서는 HLS 영상을 재생할 수 없습니다.')
  }, [source])

  useEffect(() => {
    const video = videoRef.current
    if (!video || !playback) return
    const lag = playback.playing && playback.positionUpdatedAt && serverTime
      ? Math.max(0, (Date.parse(serverTime) - Date.parse(playback.positionUpdatedAt)) / 1000) : 0
    const target = Math.max(0, playback.positionSec + lag)
    applying.current = true
    if (Math.abs(video.currentTime - target) > 1.5) video.currentTime = target
    if (playback.playing && video.paused && !needsGesture) void video.play().catch(() => setNeedsGesture(true))
    if (!playback.playing && !video.paused) video.pause()
    window.setTimeout(() => { applying.current = false }, 0)
  }, [playback, serverTime, needsGesture])

  useEffect(() => {
    const video = videoRef.current
    if (!command || !video) return
    if (command.action === 'PAUSE') video.pause()
    else void video.play().catch(() => setNeedsGesture(true))
  }, [command])

  useEffect(() => {
    if (seekTo && videoRef.current) videoRef.current.currentTime = seekTo.positionSec
  }, [seekTo])

  return <div className="player-shell"><video ref={videoRef} className="hls-player" controls={controls} playsInline
    onPlay={(event) => { if (!applying.current) onControl?.('PLAY', event.currentTarget.currentTime) }}
    onPause={(event) => { if (!applying.current) onControl?.('PAUSE', event.currentTarget.currentTime) }}
    onSeeked={(event) => { if (!applying.current) onControl?.('SEEK', event.currentTarget.currentTime) }}
    onTimeUpdate={(event) => onTimeUpdate?.(event.currentTarget.currentTime)} />
    {needsGesture && <button className="player-start" onClick={() => { void videoRef.current?.play().then(() => setNeedsGesture(false)) }}>영상 재생</button>}
    {error && <p className="notice error" role="alert">{error}</p>}
  </div>
}
