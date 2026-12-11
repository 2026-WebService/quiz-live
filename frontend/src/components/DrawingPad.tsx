import { useEffect, useRef, useState } from 'react'

interface Props { onChange: (file: File | null) => void }

const WIDTH = 640
const HEIGHT = 400

/** 그림 문제 답안용 캔버스. 그린 내용을 PNG 파일로 넘긴다. */
export default function DrawingPad({ onChange }: Props) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const drawing = useRef(false)
  const [color, setColor] = useState('#142033')
  const [size, setSize] = useState(4)
  const [empty, setEmpty] = useState(true)

  useEffect(() => { clear() }, []) // eslint-disable-line react-hooks/exhaustive-deps

  function context() {
    return canvasRef.current?.getContext('2d') ?? null
  }

  function clear() {
    const ctx = context()
    if (!ctx) return
    ctx.fillStyle = '#ffffff'
    ctx.fillRect(0, 0, WIDTH, HEIGHT)
    setEmpty(true)
    onChange(null)
  }

  function point(event: React.PointerEvent<HTMLCanvasElement>) {
    const rect = event.currentTarget.getBoundingClientRect()
    return { x: (event.clientX - rect.left) * (WIDTH / rect.width), y: (event.clientY - rect.top) * (HEIGHT / rect.height) }
  }

  function start(event: React.PointerEvent<HTMLCanvasElement>) {
    const ctx = context()
    if (!ctx) return
    event.currentTarget.setPointerCapture(event.pointerId)
    drawing.current = true
    const { x, y } = point(event)
    ctx.strokeStyle = color; ctx.lineWidth = size; ctx.lineCap = 'round'; ctx.lineJoin = 'round'
    ctx.beginPath(); ctx.moveTo(x, y); ctx.lineTo(x + 0.01, y); ctx.stroke()
  }

  function move(event: React.PointerEvent<HTMLCanvasElement>) {
    if (!drawing.current) return
    const ctx = context()
    if (!ctx) return
    const { x, y } = point(event)
    ctx.lineTo(x, y); ctx.stroke()
  }

  function end() {
    if (!drawing.current) return
    drawing.current = false
    setEmpty(false)
    canvasRef.current?.toBlob((blob) => { if (blob) onChange(new File([blob], 'drawing.png', { type: 'image/png' })) }, 'image/png')
  }

  return (
    <div className="drawing-pad">
      <canvas ref={canvasRef} width={WIDTH} height={HEIGHT} aria-label="그림 답안 캔버스"
        onPointerDown={start} onPointerMove={move} onPointerUp={end} onPointerLeave={end} onPointerCancel={end} />
      <div className="drawing-tools">
        <label>색<input type="color" value={color} onChange={(event) => setColor(event.target.value)} /></label>
        <label>굵기<input type="range" min={1} max={20} value={size} onChange={(event) => setSize(Number(event.target.value))} /></label>
        <button type="button" className="small" disabled={empty} onClick={clear}>지우기</button>
      </div>
    </div>
  )
}
