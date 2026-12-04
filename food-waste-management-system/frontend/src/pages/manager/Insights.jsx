import { useEffect, useState } from 'react'
import { TrendingDown, TrendingUp, Minus } from 'lucide-react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import OverviewKpis from '../../components/OverviewKpis.jsx'
import ImpactPanel from '../../components/ImpactPanel.jsx'
import {
  MonthlyWasteTrendChart, MonthlyCostChart, PredictedVsActualChart, TopWastedDishesChart, WasteSplitChart
} from '../../components/AnalyticsCharts.jsx'
import WasteHeatmap from '../../components/WasteHeatmap.jsx'
import { formatDate, formatPercent } from '../../utils/format.js'
import { useAppContext } from '../../context/AppContext.jsx'

const TREND_ICON = { up: TrendingUp, down: TrendingDown, flat: Minus }

export default function Insights() {
  const { dateRange } = useAppContext()
  const [comparison, setComparison] = useState(null)
  const [trend, setTrend] = useState(null)
  const [predictedVsActual, setPredictedVsActual] = useState(null)
  const [topWasted, setTopWasted] = useState(null)
  const [wasteSplit, setWasteSplit] = useState(null)
  const [heatmap, setHeatmap] = useState(null)
  const [recommendations, setRecommendations] = useState(null)
  const [issues, setIssues] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const params = { start: dateRange.start, end: dateRange.end }
      const [cmp, tr, pva, tw, split, hm, rec, iss] = await Promise.all([
        client.get('/manager/analytics/overview-comparison', { params }),
        client.get('/manager/analytics/monthly-trend'),
        client.get('/manager/analytics/predicted-vs-actual'),
        client.get('/manager/analytics/top-wasted-dishes'),
        client.get('/manager/analytics/waste-split', { params }),
        client.get('/manager/analytics/heatmap', { params }),
        client.get('/manager/analytics/recommendations'),
        client.get('/manager/issues')
      ])
      setComparison(cmp.data)
      setTrend(tr.data)
      setPredictedVsActual(pva.data)
      setTopWasted(tw.data)
      setWasteSplit(split.data)
      setHeatmap(hm.data)
      setRecommendations(rec.data)
      setIssues(iss.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dateRange.start, dateRange.end])

  async function resolveIssue(id) {
    try {
      await client.patch(`/manager/issues/${id}/resolve`)
      setIssues((prev) => prev.filter((i) => i.id !== id))
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  if (error && comparison === null) return <ErrorBox message={error} />
  if (comparison === null) return <LoadingState label="Loading insights…" />

  return (
    <div>
      <h1>Insights</h1>
      <p className="page-subtitle">Waste trends, prediction accuracy, menu recommendations and open issues — {dateRange.label.toLowerCase()}.</p>
      {error && <ErrorBox message={error} />}

      <ImpactPanel impact={comparison.impact} compact />
      <OverviewKpis overview={comparison.current} previous={comparison.previous} series={comparison.wasteSeries} />

      <div className="panel-row">
        <div className="chart-panel">
          <h2>12-month waste trend</h2>
          <MonthlyWasteTrendChart data={trend} goLiveDate={comparison.impact?.goLiveDate} />
        </div>
        <div className="chart-panel">
          <h2>Predicted vs actual attendance (last 30 days)</h2>
          <PredictedVsActualChart data={predictedVsActual} />
        </div>
      </div>

      <div className="panel-row">
        <div className="chart-panel">
          <h2>Waste by day &amp; meal</h2>
          <WasteHeatmap cells={heatmap} />
        </div>
        <div className="chart-panel">
          <h2>Waste split</h2>
          <WasteSplitChart split={wasteSplit} />
        </div>
      </div>

      <div className="panel-row">
        <div className="chart-panel">
          <h2>Top wasted dishes (last 90 days)</h2>
          <TopWastedDishesChart data={topWasted} />
          {topWasted && topWasted.length > 0 && (
            <div style={{ marginTop: 8 }}>
              {topWasted.slice(0, 5).map((d) => {
                const Icon = TREND_ICON[d.trend] || Minus
                return (
                  <span key={d.name} className="tag" style={{ display: 'inline-flex', alignItems: 'center', gap: 4 }}>
                    {d.name} <Icon size={12} color={d.trend === 'up' ? 'var(--red)' : d.trend === 'down' ? 'var(--green)' : 'var(--text-secondary)'} />
                  </span>
                )
              })}
            </div>
          )}
        </div>
        <div className="chart-panel">
          <h2>Cost of waste by month</h2>
          <MonthlyCostChart data={trend} />
        </div>
      </div>

      <div className="panel">
        <h2>Menu recommendations</h2>
        {recommendations && recommendations.length === 0 ? (
          <EmptyState>Not enough rating and waste data yet to make recommendations.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Dish</th>
                <th>Meal</th>
                <th className="num">Avg rating</th>
                <th className="num">Avg waste %</th>
                <th>Suggestion</th>
              </tr>
            </thead>
            <tbody>
              {recommendations?.map((r) => (
                <tr key={r.dish}>
                  <td>{r.dish}</td>
                  <td>{r.mealType}</td>
                  <td className="num">{r.avgRating > 0 ? r.avgRating.toFixed(1) : '—'}</td>
                  <td className="num">{formatPercent(r.wastePercent)}</td>
                  <td>{r.suggestion ? <span className="suggestion">{r.suggestion}</span> : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      <div className="panel">
        <h2>Open issues</h2>
        {issues && issues.length === 0 ? (
          <EmptyState>No open issues reported by students.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Date</th>
                <th>Meal</th>
                <th>Issue</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {issues?.map((i) => (
                <tr key={i.id}>
                  <td>{formatDate(i.mealDate)}</td>
                  <td>{i.mealType}</td>
                  <td>{i.comment}</td>
                  <td><button onClick={() => resolveIssue(i.id)}>Mark resolved</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}
