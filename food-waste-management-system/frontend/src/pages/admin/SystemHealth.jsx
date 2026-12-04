import { useEffect, useState } from 'react'
import { AreaChart, Area, ResponsiveContainer, XAxis, YAxis, Tooltip, CartesianGrid, ReferenceLine } from 'recharts'
import { Server, Timer, LifeBuoy, Target } from 'lucide-react'
import { COLORS, gridProps, axisProps, tooltipProps, AreaGradient } from '../../components/chartTheme.jsx'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import { formatDateTime, formatNumber, formatPercent } from '../../utils/format.js'
import { Badge } from '../../components/ui.jsx'

function RequirementTag({ children }) {
  return <div style={{ fontSize: 11, color: 'var(--text-secondary)', marginTop: 4 }}>{children}</div>
}

export default function SystemHealth() {
  const [health, setHealth] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const res = await client.get('/admin/system-health')
      setHealth(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    const interval = setInterval(load, 15000)
    return () => clearInterval(interval)
  }, [])

  if (error && health === null) return <ErrorBox message={error} />
  if (health === null) return <LoadingState label="Loading system health…" />

  const latencyData = health.recentLatenciesMs.map((v, i) => ({ i, latency: v }))

  return (
    <div>
      <h1>System health</h1>
      <p className="page-subtitle">Live status of the ML prediction pipeline and the data behind it.</p>
      {error && <ErrorBox message={error} />}

      <div className="kpi-row">
        <div className={`kpi ${health.mlServiceUp ? 'tone-green' : 'tone-red'}`}>
          <div className="kpi-head"><div className="kpi-label">ML service</div><div className="kpi-icon"><Server size={17} /></div></div>
          <div className="kpi-value">
            <Badge tone={health.mlServiceUp ? 'green' : 'red'}>{health.mlServiceUp ? 'Up' : 'Down'}</Badge>
          </div>
          <RequirementTag>NFR3 — Reliability</RequirementTag>
        </div>
        <div className="kpi tone-sky">
          <div className="kpi-head"><div className="kpi-label">Avg prediction latency</div><div className="kpi-icon"><Timer size={17} /></div></div>
          <div className="kpi-value">{formatNumber(health.avgPredictionLatencyMs, 0)} ms</div>
          <RequirementTag>NFR1 — Performance</RequirementTag>
        </div>
        <div className="kpi tone-amber">
          <div className="kpi-head"><div className="kpi-label">Fallback rate</div><div className="kpi-icon"><LifeBuoy size={17} /></div></div>
          <div className="kpi-value">{formatPercent(health.fallbackRatePercent)}</div>
          <RequirementTag>NFR3 — Reliability ({health.fallbackCount} of {health.totalPredictionRequests})</RequirementTag>
        </div>
        <div className="kpi tone-accent">
          <div className="kpi-head"><div className="kpi-label">Attendance within ±5%</div><div className="kpi-icon"><Target size={17} /></div></div>
          <div className="kpi-value">{health.attendanceWithinFivePercent != null ? formatPercent(health.attendanceWithinFivePercent) : '—'}</div>
          <RequirementTag>Model accuracy (holdout)</RequirementTag>
        </div>
      </div>

      <div className="chart-panel">
        <h2>Recent prediction latency (last {latencyData.length} calls)</h2>
        {latencyData.length === 0 ? (
          <p style={{ color: 'var(--text-secondary)' }}>No predictions requested yet this session.</p>
        ) : (
          <ResponsiveContainer width="100%" height={220}>
            <AreaChart data={latencyData} margin={{ top: 12, right: 12, left: -4, bottom: 0 }}>
              {AreaGradient({ id: 'latFill', color: COLORS.c2 })}
              <CartesianGrid {...gridProps} />
              <XAxis dataKey="i" {...axisProps} />
              <YAxis {...axisProps} unit=" ms" width={64} />
              <Tooltip {...tooltipProps} labelFormatter={(i) => `Call #${i}`} formatter={(v) => [`${v} ms`, 'Latency']} />
              <ReferenceLine y={health.avgPredictionLatencyMs} stroke="var(--accent)" strokeDasharray="5 5" label={{ value: `avg ${Math.round(health.avgPredictionLatencyMs)} ms`, position: 'insideTopRight', fill: 'var(--accent)', fontSize: 11, fontWeight: 600 }} />
              <Area type="monotone" dataKey="latency" stroke={COLORS.c2} strokeWidth={2.5} fill="url(#latFill)" dot={false} isAnimationActive={false} />
            </AreaChart>
          </ResponsiveContainer>
        )}
      </div>

      <div className="panel-row">
        <div className="panel">
          <h2>Model</h2>
          <table>
            <tbody>
              <tr><td>Last trained</td><td className="num">{health.modelTrainedAt ? formatDateTime(health.modelTrainedAt) : '—'}</td></tr>
            </tbody>
          </table>
        </div>
        <div className="panel">
          <h2>Record counts</h2>
          <table>
            <tbody>
              {Object.entries(health.recordCounts).map(([key, value]) => (
                <tr key={key}><td>{key}</td><td className="num">{formatNumber(value)}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  )
}
