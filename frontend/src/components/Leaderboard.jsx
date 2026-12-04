import { TrendingDown, TrendingUp, Trophy } from 'lucide-react'
import { formatKg } from '../utils/format.js'
import { EmptyState } from './StateViews.jsx'

export default function Leaderboard({ entries, highlightMessId }) {
  if (!entries || entries.length === 0) {
    return <EmptyState icon={Trophy}>Not enough data this month to rank messes yet.</EmptyState>
  }
  const best = Math.min(...entries.map((e) => e.plateWastePerStudentKg))
  return (
    <div>
      {entries.map((e) => {
        const improving = e.changeVsLastMonthPercent < -0.5
        const worsening = e.changeVsLastMonthPercent > 0.5
        const mine = highlightMessId === e.messId
        // Full bar = the best (lowest-waste) mess; others scale down relative to it.
        const barPct = e.plateWastePerStudentKg > 0 ? Math.max(8, (best / e.plateWastePerStudentKg) * 100) : 100
        return (
          <div className={`leaderboard-row ${mine ? 'mine' : ''}`} key={e.messId}>
            <div className={`leaderboard-rank ${e.rank <= 3 ? `rank-${e.rank}` : ''}`}>{e.rank}</div>
            <div style={{ flex: 1, minWidth: 0 }}>
              <div style={{ fontWeight: 650 }}>{e.messName}{mine ? ' · your mess' : ''}</div>
              <div className="small muted">{formatKg(e.plateWastePerStudentKg)} plate waste / student</div>
              <div className="leaderboard-bar"><div style={{ width: `${Math.min(100, barPct)}%` }} /></div>
            </div>
            {(improving || worsening) && (
              <div className={`kpi-delta ${improving ? 'good' : 'bad'}`} style={{ marginTop: 0 }}>
                {improving ? <TrendingDown size={13} /> : <TrendingUp size={13} />}
                {Math.abs(e.changeVsLastMonthPercent).toFixed(1)}%
              </div>
            )}
          </div>
        )
      })}
    </div>
  )
}
