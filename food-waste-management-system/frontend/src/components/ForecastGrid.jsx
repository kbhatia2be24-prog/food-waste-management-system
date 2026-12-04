import { Fragment, useState } from 'react'
import { formatDate, formatKg, titleCase } from '../utils/format.js'
import { EmptyState } from './StateViews.jsx'
import { Drawer } from './ui.jsx'
import RiskBadge from './RiskBadge.jsx'
import FactorsPanel from './FactorsPanel.jsx'

const MEAL_TYPES = ['BREAKFAST', 'LUNCH', 'DINNER']

/** One mess's week: a row per meal slot, a column per day. */
function MessGrid({ cells, onSelect }) {
  const dates = [...new Set(cells.map((c) => c.mealDate))].sort()

  function cellFor(date, mealType) {
    return cells.find((c) => c.mealDate === date && c.mealType === mealType)
  }

  return (
    <div style={{ overflowX: 'auto' }}>
      <div className="forecast-grid" style={{ gridTemplateColumns: `90px repeat(${dates.length}, minmax(96px, 1fr))` }}>
        <div />
        {dates.map((d) => (
          <div key={d} className="heatmap-col-label" style={{ fontWeight: 500 }}>{formatDate(d)}</div>
        ))}
        {MEAL_TYPES.map((mealType) => (
          <Fragment key={mealType}>
            <div className="heatmap-row-label">{titleCase(mealType)}</div>
            {dates.map((d) => {
              const cell = cellFor(d, mealType)
              if (!cell) return <div key={`${d}-${mealType}`} />
              return (
                <div
                  key={`${d}-${mealType}`}
                  className={`forecast-cell forecast-cell-risk-${cell.risk}`}
                  onClick={() => onSelect(cell)}
                >
                  <div className="forecast-cell-students">{cell.predictedAttendance}</div>
                  <div className="small muted">students</div>
                  <div className="forecast-cell-kg">{formatKg(cell.recommendedKg)}</div>
                </div>
              )
            })}
          </Fragment>
        ))}
      </div>
    </div>
  )
}

export default function ForecastGrid({ cells }) {
  const [selected, setSelected] = useState(null)

  if (!cells || cells.length === 0) {
    return <EmptyState>No upcoming meals to forecast yet.</EmptyState>
  }

  // A slot is a date and a meal type, which is unique within one mess but not across messes. When
  // the answer covers several, each gets its own labelled grid; drawing them into one would show
  // whichever mess happened to come back first and quietly drop the rest.
  const byMess = new Map()
  for (const cell of cells) {
    if (!byMess.has(cell.messId)) byMess.set(cell.messId, { name: cell.messName, cells: [] })
    byMess.get(cell.messId).cells.push(cell)
  }
  const messes = [...byMess.entries()].sort((a, b) => (a[1].name || '').localeCompare(b[1].name || ''))

  return (
    <div>
      {messes.length === 1 ? (
        <MessGrid cells={messes[0][1].cells} onSelect={setSelected} />
      ) : (
        messes.map(([messId, mess], index) => (
          <div key={messId} style={{ marginTop: index === 0 ? 0 : 22 }}>
            <h2 style={{ fontSize: 15, margin: '0 0 8px' }}>{mess.name}</h2>
            <MessGrid cells={mess.cells} onSelect={setSelected} />
          </div>
        ))
      )}
      <div className="planner-legend" style={{ marginTop: 14 }}>
        <span><i style={{ background: 'var(--green)' }} />Low risk</span>
        <span><i style={{ background: 'var(--amber)' }} />Medium</span>
        <span><i style={{ background: 'var(--red)' }} />High waste risk</span>
        <span><i style={{ background: 'var(--violet)' }} />Shortage risk</span>
      </div>

      <Drawer open={!!selected} title={selected ? `${titleCase(selected.mealType)} — ${formatDate(selected.mealDate)}` : ''} onClose={() => setSelected(null)}>
        {selected && (
          <div>
            <div className="spread" style={{ marginBottom: 12 }}>
              <span style={{ fontWeight: 650 }}>{selected.messName}</span>
              <RiskBadge risk={selected.risk} />
            </div>
            <table>
              <tbody>
                <tr><td>Predicted attendance</td><td className="num">{selected.predictedAttendance}</td></tr>
                <tr><td>Recommended</td><td className="num">{formatKg(selected.recommendedKg)}</td></tr>
                <tr><td>Expected waste</td><td className="num">{formatKg(selected.expectedWasteKg)}</td></tr>
              </tbody>
            </table>
            <p style={{ fontSize: 13 }}>{selected.message}</p>
            <h2 style={{ marginTop: 16 }}>Why this number</h2>
            <FactorsPanel
              factors={selected.factors}
              rangeLow={selected.rangeLow}
              rangeHigh={selected.rangeHigh}
              predictedAttendance={selected.predictedAttendance}
            />
          </div>
        )}
      </Drawer>
    </div>
  )
}
