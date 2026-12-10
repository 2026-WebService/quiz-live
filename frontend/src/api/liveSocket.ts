import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { apiUrl, getTokens } from './client'
import type { ChatMessage } from '../types'

export function connectLiveSocket(sessionId: number, onEvent: () => void, onChat: (message: ChatMessage) => void, onError: (message: string) => void) {
  const origin = new URL(apiUrl('/'), window.location.origin).origin
  const client = new Client({
    webSocketFactory: () => new SockJS(`${origin}/ws`),
    connectHeaders: { Authorization: `Bearer ${getTokens()?.accessToken ?? ''}` },
    reconnectDelay: 3000,
    beforeConnect: () => { client.connectHeaders = { Authorization: `Bearer ${getTokens()?.accessToken ?? ''}` } },
    onConnect: () => {
      client.subscribe(`/topic/live-sessions.${sessionId}`, onEvent)
      client.subscribe(`/topic/live-sessions.${sessionId}.chat`, (frame) => {
        try { onChat(JSON.parse(frame.body) as ChatMessage) } catch { onError('채팅 메시지를 읽지 못했습니다.') }
      })
      client.subscribe('/user/queue/errors', (frame) => {
        try { onError((JSON.parse(frame.body) as { message?: string }).message ?? '실시간 요청에 실패했습니다.') }
        catch { onError('실시간 요청에 실패했습니다.') }
      })
      onEvent()
    },
    onStompError: () => onError('실시간 연결에 실패했습니다.'),
  })
  client.activate()
  const onAuthChanged = () => {
    if (!getTokens()) return
    void client.deactivate().then(() => client.activate())
  }
  window.addEventListener('quiz-live:auth-changed', onAuthChanged)
  return {
    sendChat: (content: string) => {
      if (!client.connected) throw new Error('채팅 연결이 끊겼습니다. 잠시 후 다시 시도해 주세요.')
      client.publish({ destination: `/app/live-sessions/${sessionId}/chat`, body: JSON.stringify({ content }) })
    },
    close: () => { window.removeEventListener('quiz-live:auth-changed', onAuthChanged); void client.deactivate() },
  }
}
