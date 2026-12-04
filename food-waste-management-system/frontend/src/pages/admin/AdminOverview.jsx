import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import OverviewKpis from '../../components/OverviewKpis.jsx'
import ImpactPanel from '../../components/ImpactPanel.jsx'
import Leaderboard from '../../components/Leaderboard.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import { formatDate, formatDateTime, formatINR, formatKg, formatPercent, titleCase } from '../../utils/format.js'
import { useAppContext } from '../../context/AppContext.jsx'
import { useAuth } from '../../context/AuthContext.jsx'
import { Link } from 'react-router-dom'
import { ScanSearch, RefreshCcw, FileDown } from 'lucide-react'
import { greeting } from '../../lib/useNow.js'

export default function AdminOverview() {
  const { dateRange, selectedMessId } = useAppContext()
  const { user } = useAuth()
  const [data, setData] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const res = await client.get('/admin/overview', {
        params: { start: dateRange.start, end: dateRange.end, messId: selectedMessId ?? undefined }
      })
      setData(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dateRange.start, dateRange.end, selectedMessId])

  if (error && data === null) return <ErrorBox message={error} />
  if (data === null) return <LoadingState label="Loading overview…" />

  return (
    <div>
      <div className="page-head">
        <div>
          <h1>{greeting()}, {user?.name?.split(' ')[0]}</h1>
          <p className="page-subtitle">
            {selectedMessId
              ? `${data.messes[0]?.messName || 'Selected mess'}, ${dateRange.label.toLowerCase()}.`
              : `Combined performance across all ${data.messes.length} messes, ${dateRange.label.toLowerCase()}.`}
          </p>
        </div>
        <div className="form-actions" style={{ marginTop: 0, marginBottom: 24 }}>
          <Link to="/admin/anomalies"><button><ScanSearch size={15} /> Scan anomalies</button></Link>
          <Link to="/admin/ml"><button><RefreshCcw size={15} /> Model</button></Link>
          <Link to="/admin/reports"><button className="primary"><FileDown size={15} /> Reports</button></Link>
        </div>
      </div>
      {error && <ErrorBox message={error} />}

      <ImpactPanel impact={data.impact} />
      <OverviewKpis overview={data.combined} />

      <div className="panel-row">
        <div className="panel" style={{ flex: 2 }}>
          <h2>By mess</h2>
          {data.messes.length === 0 ? (
            <EmptyState>No messes configured yet.</EmptyState>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Mess</th>
                  <th className="num">Prepared</th>
                  <th className="num">Served</th>
                  <th className="num">Wasted</th>
                  <th className="num">Waste %</th>
                  <th className="num">Cost of waste</th>
                  <th className="num">Waste reduction</th>
                </tr>
              </thead>
              <tbody>
                {data.messes.map((m) => (
                  <tr key={m.messId}>
                    <td style={{ fontWeight: 600 }}>{m.messName}</td>
                    <td className="num">{formatKg(m.overview.preparedKg)}</td>
                    <td className="num">{formatKg(m.overview.servedKg)}</td>
                    <td className="num">{formatKg(m.overview.wastedKg)}</td>
                    <td className="num">{formatPercent(m.overview.wastePercent)}</td>
                    <td className="num">{formatINR(m.overview.wasteCostInr)}</td>
                    <td className="num"><span className="badge badge-tone-green">{formatPercent(m.overview.wasteReductionPercent)}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
        <div className="panel" style={{ flex: 1, minWidth: 260 }}>
          <h2>Leaderboard — this month</h2>
          <Leaderboard entries={data.leaderboard} />
        </div>
      </div>

      <div className="panel">
        <h2>Recent predictions across all messes</h2>
        {data.recentPredictions.length === 0 ? (
          <EmptyState>No predictions requested yet.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Mess</th>
                <th>Meal</th>
                <th>Date</th>
                <th className="num">Predicted</th>
                <th className="num">Recommended</th>
                <th>Risk</th>
                <th>Requested</th>
              </tr>
            </thead>
            <tbody>
              {data.recentPredictions.map((p) => (
                <tr key={p.id}>
                  <td>{p.messName}</td>
                  <td>{titleCase(p.mealType)}</td>
                  <td>{formatDate(p.mealDate)}</td>
                  <td className="num">{p.predictedAttendance}</td>
                  <td className="num">{formatKg(p.recommendedKg)}</td>
                  <td><RiskBadge risk={p.risk} /></td>
                  <td>{formatDateTime(p.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}
