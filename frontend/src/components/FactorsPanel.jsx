import { useEffect, useRef } from 'react'
import { EmptyState } from './StateViews.jsx'
import { gsap, prefersReducedMotion } from '../lib/motion.jsx'

export default function FactorsPanel({ factors, rangeLow, rangeHigh, predictedAttendance }) {
  const ref = useRef(null)

  // Bars grow out from the zero line each time the explanation changes.
  useEffect(() => {
    if (!ref.current || prefersReducedMotion()) return
    const bars = ref.current.querySelectorAll('.factor-bar-fill')
    gsap.fromTo(bars, { scaleX: 0 }, {
      scaleX: 1, duration: 0.8, ease: 'power3.out', stagger: 0.05,
      transformOrigin: (i, el) => (el.classList.contains('positive') ? 'left center' : 'right center')
    })
  }, [factors])

  if ((!factors || factors.length === 0) && rangeLow == null) {
    return <EmptyState>No explanation available for this prediction.</EmptyState>
  }

  const maxAbs = factors && factors.length > 0
    ? Math.max(1, ...factors.map((f) => Math.abs(f.contributionStudents)))
    : 1

  const rangeSpan = rangeLow != null && rangeHigh != null ? rangeHigh - rangeLow : null

  return (
    <div ref={ref}>
      {rangeLow != null && rangeHigh != null && (
        <div style={{ marginBottom: 16 }}>
          <div className="spread small muted" style={{ marginBottom: 6 }}>
            <span>Expected range</span>
            <span><strong style={{ color: 'var(--text)' }}>{rangeLow}–{rangeHigh}</strong> students{predictedAttendance != null ? ` · most likely ${predictedAttendance}` : ''}</span>
          </div>
          {rangeSpan > 0 && predictedAttendance != null && (
            <div style={{ position: 'relative', height: 10, borderRadius: 999, background: 'linear-gradient(90deg, var(--accent-soft), var(--accent-ring), var(--accent-soft))' }}>
              <div
                style={{
                  position: 'absolute', top: -3, width: 16, height: 16, borderRadius: '50%',
                  left: `calc(${Math.min(100, Math.max(0, ((predictedAttendance - rangeLow) / rangeSpan) * 100))}% - 8px)`,
                  background: 'var(--accent)', boxShadow: '0 0 0 4px var(--accent-soft)'
                }}
              />
            </div>
          )}
        </div>
      )}
      {factors && factors.length > 0 && (
        <div>
          {factors.map((f) => {
            const pct = (Math.abs(f.contributionStudents) / maxAbs) * 50
            const positive = f.contributionStudents >= 0
            return (
              <div className="factor-row" key={f.factor}>
                <span>{f.label}</span>
                <div className="factor-bar-track">
                  <div className="factor-bar-zero" />
                  <div className={`factor-bar-fill ${positive ? 'positive' : 'negative'}`} style={{ width: `${pct}%` }} />
                </div>
                <span style={{ textAlign: 'right', fontWeight: 700, color: positive ? 'var(--accent)' : 'var(--red)' }}>
                  {positive ? '+' : ''}{f.contributionStudents}
                </span>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}
