import { useEffect, useState } from 'react'
import { BarChart, Bar, Cell, AreaChart, Area, ComposedChart, Line, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ResponsiveContainer } from 'recharts'
import { RefreshCcw, Cpu, Target, Database, Award } from 'lucide-react'
import { SERIES, COLORS, gridProps, axisProps, tooltipProps, barTooltipProps, legendProps, AreaGradient, BarGradient } from '../../components/chartTheme.jsx'
import { AnimatedNumber } from '../../lib/motion.jsx'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox, EmptyState } from '../../components/StateViews.jsx'
import { formatDateTime, formatPercent } from '../../utils/format.js'
import { useAppContext } from '../../context/AppContext.jsx'

const CHART_COLORS = SERIES

function ModelTable({ title, target }) {
  if (!target) return null
  const models = target.models || {}
  return (
    <div className="panel">
      <h2>{title}</h2>
      <table>
        <thead>
          <tr>
            <th>Model</th>
            <th className="num">MAE</th>
            <th className="num">RMSE</th>
            <th className="num">R²</th>
          </tr>
        </thead>
        <tbody>
          {Object.entries(models).map(([name, m]) => (
            <tr key={name} style={{ fontWeight: name === target.selected_model ? 650 : 400, background: name === target.selected_model ? 'var(--accent-soft)' : undefined }}>
              <td><span className="row">{name}{name === target.selected_model && <span className="badge badge-tone-accent"><Award size={11} /> Selected</span>}</span></td>
              <td className="num">{m.mae}</td>
              <td className="num">{m.rmse}</td>
              <td className="num">{m.r2}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

function RmseChart({ target }) {
  if (!target) return null
  const data = Object.entries(target.models || {}).map(([name, m]) => ({ name, rmse: m.rmse }))
  return (
    <ResponsiveContainer width="100%" height={220}>
      <BarChart data={data}>
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="name" {...axisProps} />
        <YAxis {...axisProps} />
        <Tooltip {...barTooltipProps} />
        <Bar dataKey="rmse" radius={[8, 8, 3, 3]} maxBarSize={48} animationDuration={1000}>
          {data.map((d, i) => <Cell key={d.name} fill={CHART_COLORS[i % CHART_COLORS.length]} />)}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}

function FeatureImportanceChart({ target }) {
  if (!target || !target.feature_importances) return null
  const data = Object.entries(target.feature_importances).map(([name, value]) => ({ name, value }))
  if (data.length === 0) return <EmptyState>No feature importance data available.</EmptyState>
  return (
    <ResponsiveContainer width="100%" height={260}>
      <BarChart data={data} layout="vertical" margin={{ top: 8, right: 16, left: 16, bottom: 0 }}>
        <CartesianGrid {...gridProps} />
        {BarGradient({ id: 'featBar', from: COLORS.c1, to: COLORS.c2 })}
        <XAxis type="number" {...axisProps} />
        <YAxis type="category" dataKey="name" width={150} {...axisProps} />
        <Tooltip {...barTooltipProps} formatter={(v) => [Number(v).toFixed(3), 'Importance']} />
        <Bar dataKey="value" fill="url(#featBar)" radius={[3, 8, 8, 3]} maxBarSize={20} animationDuration={1000} />
      </BarChart>
    </ResponsiveContainer>
  )
}

function WeeklyAccuracyChart({ data }) {
  if (!data || data.length === 0) return <EmptyState>No weekly accuracy data yet.</EmptyState>
  return (
    <ResponsiveContainer width="100%" height={220}>
      <AreaChart data={data} margin={{ top: 8, right: 8, left: -10, bottom: 0 }}>
        {AreaGradient({ id: 'accFill', color: COLORS.c1 })}
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="week" {...axisProps} />
        <YAxis {...axisProps} unit="%" domain={[0, 100]} />
        <Tooltip {...tooltipProps} formatter={(v) => [`${v}%`, 'Within ±5%']} />
        <Area type="monotone" dataKey="withinFivePercent" stroke={COLORS.c1} strokeWidth={2.5} fill="url(#accFill)" dot={{ r: 3, fill: 'var(--panel-solid)', strokeWidth: 2 }} animationDuration={1200} />
      </AreaChart>
    </ResponsiveContainer>
  )
}

function PredictedVsActualChart({ data }) {
  if (!data || data.length === 0) return <EmptyState>No predicted-vs-actual data yet.</EmptyState>
  return (
    <ResponsiveContainer width="100%" height={240}>
      <ComposedChart data={data} margin={{ top: 8, right: 8, left: -10, bottom: 0 }}>
        {AreaGradient({ id: 'mlPred', color: COLORS.c1, opacity: 0.22 })}
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="date" {...axisProps} interval={Math.max(0, Math.floor(data.length / 10))} />
        <YAxis {...axisProps} />
        <Tooltip {...tooltipProps} />
        <Legend {...legendProps} />
        <Area type="monotone" dataKey="predicted" stroke={COLORS.c1} strokeWidth={2.5} fill="url(#mlPred)" dot={false} name="Predicted" />
        <Line type="monotone" dataKey="actual" stroke={COLORS.c3} strokeWidth={2} strokeDasharray="5 4" dot={false} name="Actual" />
      </ComposedChart>
    </ResponsiveContainer>
  )
}

export default function AdminMl() {
  const { selectedMessId } = useAppContext()
  const [metrics, setMetrics] = useState(null)
  const [holdout, setHoldout] = useState(null)
  const [error, setError] = useState('')
  const [retraining, setRetraining] = useState(false)
  const [beforeMetrics, setBeforeMetrics] = useState(null)
  const [afterMetrics, setAfterMetrics] = useState(null)

  async function load() {
    setError('')
    try {
      const [metricsRes, holdoutRes] = await Promise.all([
        client.get('/admin/ml/metrics'),
        client.get('/admin/analytics/predicted-vs-actual', {
          params: { days: 90, messId: selectedMessId ?? undefined }
        })
      ])
      setMetrics(metricsRes.data)
      setHoldout(holdoutRes.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedMessId])

  async function retrain() {
    setRetraining(true)
    setError('')
    setBeforeMetrics(metrics)
    setAfterMetrics(null)
    try {
      const res = await client.post('/admin/ml/retrain')
      setMetrics(res.data)
      setAfterMetrics(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setRetraining(false)
    }
  }

  if (error && metrics === null) return <ErrorBox message={error} />
  if (metrics === null) return <LoadingState label="Loading model metrics…" />

  const attendanceTarget = metrics.targets?.attendance
  const servedTarget = metrics.targets?.served_kg
  const history = metrics.training_history || []
  const holdoutData = (holdout || []).map((p) => ({ date: p.date, predicted: p.predicted, actual: p.actual }))

  return (
    <div>
      <h1>ML model</h1>
      <p className="page-subtitle">
        Trained at {formatDateTime(metrics.trained_at)} on {metrics.training_rows} historical meal records.
      </p>
      {error && <ErrorBox message={error} />}

      <div className="kpi-row">
        <div className="kpi tone-green">
          <div className="kpi-head"><div className="kpi-label">Within ±5% (attendance)</div><div className="kpi-icon"><Target size={17} /></div></div>
          <div className="kpi-value">{metrics.attendance_within_5pct_percent != null ? <AnimatedNumber value={metrics.attendance_within_5pct_percent} format={(v) => formatPercent(v)} /> : '—'}</div>
          <div className="kpi-delta neutral">of meals in the holdout set</div>
        </div>
        <div className="kpi tone-accent">
          <div className="kpi-head"><div className="kpi-label">Attendance model</div><div className="kpi-icon"><Cpu size={17} /></div></div>
          <div className="kpi-value" style={{ fontSize: 19 }}>{attendanceTarget?.selected_model || '—'}</div>
          <div className="kpi-delta neutral">MAE {attendanceTarget?.models?.[attendanceTarget?.selected_model]?.mae ?? '—'} students</div>
        </div>
        <div className="kpi tone-sky">
          <div className="kpi-head"><div className="kpi-label">Training rows</div><div className="kpi-icon"><Database size={17} /></div></div>
          <div className="kpi-value"><AnimatedNumber value={metrics.training_rows} format={(v) => Math.round(v).toLocaleString('en-IN')} /></div>
          <div className="kpi-delta neutral">historical meal records</div>
        </div>
      </div>

      {beforeMetrics && afterMetrics && (
        <div className="result-card" style={{ marginBottom: 20 }}>
          <h2>Retrain result</h2>
          <table>
            <thead><tr><th></th><th className="num">Before</th><th className="num">After</th></tr></thead>
            <tbody>
              <tr>
                <td>Attendance MAE ({afterMetrics.targets.attendance.selected_model})</td>
                <td className="num">{beforeMetrics.targets.attendance.models[beforeMetrics.targets.attendance.selected_model].mae}</td>
                <td className="num">{afterMetrics.targets.attendance.models[afterMetrics.targets.attendance.selected_model].mae}</td>
              </tr>
              <tr>
                <td>Within ±5%</td>
                <td className="num">{beforeMetrics.attendance_within_5pct_percent}%</td>
                <td className="num">{afterMetrics.attendance_within_5pct_percent}%</td>
              </tr>
            </tbody>
          </table>
        </div>
      )}

      <div className="form-actions" style={{ marginBottom: 16 }}>
        <button className="primary" disabled={retraining} onClick={retrain}>
          <RefreshCcw size={15} className={retraining ? 'spin' : ''} /> {retraining ? 'Retraining…' : 'Retrain model'}
        </button>
      </div>

      <div className="panel-row">
        <ModelTable title="Attendance model comparison" target={attendanceTarget} />
        <ModelTable title="Served kg model comparison" target={servedTarget} />
      </div>

      <div className="panel-row">
        <div className="chart-panel">
          <h2>RMSE by model — attendance</h2>
          <RmseChart target={attendanceTarget} />
        </div>
        <div className="chart-panel">
          <h2>Weekly accuracy trend</h2>
          <WeeklyAccuracyChart data={metrics.weekly_accuracy_trend} />
        </div>
      </div>

      <div className="chart-panel">
        <h2>Predicted vs actual attendance (holdout / recent)</h2>
        <PredictedVsActualChart data={holdoutData} />
      </div>

      <div className="chart-panel">
        <h2>Feature importance — attendance</h2>
        <FeatureImportanceChart target={attendanceTarget} />
      </div>

      <div className="panel">
        <h2>Training history</h2>
        {history.length === 0 ? (
          <EmptyState>No training runs recorded yet.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Trained at</th>
                <th className="num">Rows</th>
                <th>Attendance model</th>
                <th className="num">MAE</th>
                <th className="num">RMSE</th>
                <th className="num">Within ±5%</th>
              </tr>
            </thead>
            <tbody>
              {[...history].reverse().map((h, i) => (
                <tr key={i}>
                  <td>{formatDateTime(h.trained_at)}</td>
                  <td className="num">{h.training_rows}</td>
                  <td>{h.attendance_selected_model}</td>
                  <td className="num">{h.attendance_mae}</td>
                  <td className="num">{h.attendance_rmse}</td>
                  <td className="num">{h.attendance_within_5pct_percent}%</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}
