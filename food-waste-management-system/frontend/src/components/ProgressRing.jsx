import { useEffect, useRef } from 'react'
import { gsap, prefersReducedMotion } from '../lib/motion.jsx'

export default function ProgressRing({ value, total, label, size = 168, stroke = 14 }) {
  const circleRef = useRef(null)
  const r = (size - stroke) / 2
  const c = 2 * Math.PI * r
  const pct = total > 0 ? value / total : 0

  useEffect(() => {
    const el = circleRef.current
    if (!el) return
    const target = c * (1 - pct)
    if (prefersReducedMotion()) {
      el.style.strokeDashoffset = target
      return
    }
    gsap.fromTo(el, { strokeDashoffset: c }, { strokeDashoffset: target, duration: 1.6, ease: 'power3.out', delay: 0.2 })
  }, [c, pct])

  return (
    <div className="progress-ring" style={{ width: size, height: size }}>
      <svg width={size} height={size}>
        <defs>
          <linearGradient id="ringGrad" x1="0" y1="0" x2="1" y2="1">
            <stop offset="0%" stopColor="#A7F3D0" />
            <stop offset="100%" stopColor="#34D399" />
          </linearGradient>
        </defs>
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="rgba(255,255,255,0.12)" strokeWidth={stroke} />
        <circle
          ref={circleRef}
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          stroke="url(#ringGrad)"
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={c}
          strokeDashoffset={c}
          style={{ filter: 'drop-shadow(0 0 8px rgba(52,211,153,0.6))' }}
        />
      </svg>
      <div className="progress-ring-label">
        <div>
          <strong>{Math.round(pct * 100)}%</strong>
          <span>{label}</span>
        </div>
      </div>
    </div>
  )
}
