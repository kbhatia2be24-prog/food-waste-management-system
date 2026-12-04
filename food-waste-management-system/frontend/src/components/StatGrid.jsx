import { AnimatedNumber } from '../lib/motion.jsx'

/** Compact grid of labelled numbers, used for prediction / entry results. */
export default function StatGrid({ items }) {
  return (
    <div className="stat-grid">
      {items.map((it) => (
        <div className={`stat-cell ${it.tone ? `tone-${it.tone}` : ''}`} key={it.label}>
          <div className="stat-label">{it.label}</div>
          <div className="stat-value">
            {typeof it.value === 'number' && it.format
              ? <AnimatedNumber value={it.value} format={it.format} duration={0.9} />
              : it.value ?? '—'}
          </div>
          {it.sub && <div className="stat-sub">{it.sub}</div>}
        </div>
      ))}
    </div>
  )
}
