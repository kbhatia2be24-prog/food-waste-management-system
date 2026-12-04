import { Fragment } from 'react'
import { EmptyState } from './StateViews.jsx'

const DAYS = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
const MEALS = ['BREAKFAST', 'LUNCH', 'DINNER']

// Green (low waste) → amber → red (high waste), relative to the worst cell in range.
function colorFor(pct, max) {
  if (!max || pct === 0) return 'var(--border)'
  const ratio = Math.min(1, pct / max)
  const hue = Math.round(158 - ratio * 158)
  const light = 40 + Math.round((1 - Math.abs(ratio - 0.5) * 2) * 6)
  return `hsl(${hue} 72% ${light}%)`
}

export default function WasteHeatmap({ cells }) {
  if (!cells || cells.length === 0) return <EmptyState>No waste data for this period.</EmptyState>
  const max = Math.max(...cells.map((c) => c.avgWastePercent), 1)
  const worst = cells.reduce((a, b) => (b.avgWastePercent > a.avgWastePercent ? b : a), cells[0])

  function cellFor(day, meal) {
    return cells.find((c) => c.dayOfWeek === day && c.mealType === meal)
  }

  return (
    <div>
      <div className="heatmap-grid">
        <div />
        {MEALS.map((m) => <div key={m} className="heatmap-col-label">{m.charAt(0) + m.slice(1).toLowerCase()}</div>)}
        {DAYS.map((day) => (
          <Fragment key={day}>
            <div className="heatmap-row-label">{day}</div>
            {MEALS.map((meal) => {
              const cell = cellFor(day, meal)
              const pct = cell ? cell.avgWastePercent : 0
              return (
                <div
                  key={`${day}-${meal}`}
                  className="heatmap-cell"
                  style={{ background: colorFor(pct, max), color: pct === 0 ? 'var(--text-muted)' : '#fff' }}
                  title={`${day} ${meal.toLowerCase()}: ${pct}% waste`}
                >
                  {pct}%
                </div>
              )
            })}
          </Fragment>
        ))}
      </div>
      <div className="heatmap-legend">
        <span>Low</span>
        <div className="heatmap-legend-bar" style={{ background: 'linear-gradient(90deg, hsl(158 72% 40%), hsl(79 72% 46%), hsl(30 72% 44%), hsl(0 72% 40%))' }} />
        <span>High</span>
        {worst && worst.avgWastePercent > 0 && (
          <span style={{ marginLeft: 'auto' }}>
            Worst slot: <strong style={{ color: 'var(--red)' }}>{worst.dayOfWeek} {worst.mealType.toLowerCase()}</strong> ({worst.avgWastePercent}%)
          </span>
        )}
      </div>
    </div>
  )
}
