import {
  ResponsiveContainer, AreaChart, Area, ComposedChart, Line, BarChart, Bar, XAxis, YAxis, CartesianGrid, Tooltip, Legend, ReferenceLine, Cell
} from 'recharts'
import { EmptyState } from './StateViews.jsx'
import { COLORS, gridProps, axisProps, tooltipProps, barTooltipProps, legendProps, AreaGradient, BarGradient } from './chartTheme.jsx'
import { formatKg } from '../utils/format.js'

function goLiveMonthLabel(goLiveDate) {
  if (!goLiveDate) return null
  const d = new Date(goLiveDate)
  return d.toLocaleDateString('en-US', { month: 'short', year: 'numeric' })
}

export function MonthlyWasteTrendChart({ data, goLiveDate }) {
  if (!data || data.length === 0) return <EmptyState>No waste data recorded yet for this period.</EmptyState>
  const goLiveLabel = goLiveMonthLabel(goLiveDate)
  const showGoLive = goLiveLabel && data.some((d) => d.month === goLiveLabel)
  return (
    <ResponsiveContainer width="100%" height={270}>
      <AreaChart data={data} margin={{ top: 18, right: 12, left: -6, bottom: 0 }}>
        {AreaGradient({ id: 'wasteTrend', color: COLORS.c1 })}
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="month" {...axisProps} />
        <YAxis {...axisProps} unit=" kg" width={64} />
        <Tooltip {...tooltipProps} formatter={(value) => [`${value} kg`, 'Waste']} />
        {showGoLive && (
          <ReferenceLine
            x={goLiveLabel}
            strokeDasharray="4 4"
            label={{ value: 'Go-live', fontSize: 11, position: 'top', fill: 'var(--accent)', fontWeight: 700 }}
          />
        )}
        <Area
          type="monotone"
          dataKey="wastedKg"
          stroke={COLORS.c1}
          strokeWidth={2.5}
          fill="url(#wasteTrend)"
          dot={false}
          activeDot={{ r: 5, strokeWidth: 2, stroke: 'var(--panel-solid)' }}
          name="Waste (kg)"
          animationDuration={1200}
        />
      </AreaChart>
    </ResponsiveContainer>
  )
}

export function MonthlyCostChart({ data }) {
  if (!data || data.length === 0) return <EmptyState>No waste cost data yet for this period.</EmptyState>
  return (
    <ResponsiveContainer width="100%" height={240}>
      <BarChart data={data} margin={{ top: 8, right: 12, left: -6, bottom: 0 }}>
        {BarGradient({ id: 'costBar', from: COLORS.c3, to: 'var(--chart-5)', vertical: true })}
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="month" {...axisProps} tick={{ ...axisProps.tick, fontSize: 11 }} />
        <YAxis {...axisProps} width={64} />
        <Tooltip {...barTooltipProps} formatter={(value) => [`₹${Number(value).toLocaleString('en-IN')}`, 'Cost of waste']} />
        <Bar dataKey="costInr" fill="url(#costBar)" radius={[8, 8, 3, 3]} maxBarSize={34} animationDuration={1000} />
      </BarChart>
    </ResponsiveContainer>
  )
}

export function PredictedVsActualChart({ data }) {
  if (!data || data.length === 0) return <EmptyState>No predictions recorded in the last 30 days.</EmptyState>
  const chartData = data.map((d) => ({ label: `${d.date} ${d.mealType.slice(0, 1)}`, predicted: d.predicted, actual: d.actual }))
  return (
    <ResponsiveContainer width="100%" height={270}>
      <ComposedChart data={chartData} margin={{ top: 8, right: 12, left: -10, bottom: 0 }}>
        {AreaGradient({ id: 'pvaPred', color: COLORS.c1, opacity: 0.22 })}
        <CartesianGrid {...gridProps} />
        <XAxis dataKey="label" {...axisProps} tick={{ ...axisProps.tick, fontSize: 10.5 }} interval={Math.max(0, Math.floor(chartData.length / 8))} />
        <YAxis {...axisProps} />
        <Tooltip {...tooltipProps} />
        <Legend {...legendProps} />
        <Area type="monotone" dataKey="predicted" stroke={COLORS.c1} strokeWidth={2.5} fill="url(#pvaPred)" dot={false} name="Predicted attendance" animationDuration={1200} />
        <Line type="monotone" dataKey="actual" stroke={COLORS.c3} strokeWidth={2} strokeDasharray="5 4" dot={false} name="Actual attendance" animationDuration={1400} />
      </ComposedChart>
    </ResponsiveContainer>
  )
}

export function TopWastedDishesChart({ data }) {
  if (!data || data.length === 0) return <EmptyState>No waste attributed to specific dishes yet.</EmptyState>
  return (
    <ResponsiveContainer width="100%" height={Math.max(220, data.length * 34)}>
      <BarChart data={data} layout="vertical" margin={{ top: 4, right: 16, left: 8, bottom: 0 }}>
        {BarGradient({ id: 'dishBar', from: COLORS.c1, to: COLORS.c2 })}
        <CartesianGrid {...gridProps} horizontal={false} vertical />
        <XAxis type="number" {...axisProps} unit=" kg" />
        <YAxis type="category" dataKey="name" width={140} {...axisProps} />
        <Tooltip {...barTooltipProps} formatter={(value) => [`${value} kg`, 'Waste']} />
        <Bar dataKey="wasteKg" radius={[3, 8, 8, 3]} maxBarSize={22} animationDuration={1000}>
          {data.map((d, i) => <Cell key={d.name} fill={i === 0 ? 'var(--chart-5)' : 'url(#dishBar)'} />)}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  )
}

export function WasteSplitChart({ split }) {
  if (!split) return null
  const total = split.kitchenLeftoverKg + split.plateWasteKg
  if (total === 0) return <EmptyState>No waste recorded yet for this period.</EmptyState>
  const leftoverPct = Math.round((split.kitchenLeftoverKg / total) * 100)
  return (
    <div>
      <div className="split-bar">
        <div style={{ width: `${leftoverPct}%`, background: `linear-gradient(90deg, var(--chart-2), var(--chart-1))` }} />
        <div style={{ width: `${100 - leftoverPct}%`, background: `linear-gradient(90deg, var(--chart-4), var(--chart-5))` }} />
      </div>
      <div className="split-legend">
        <div className="split-legend-item">
          <span className="small muted"><span className="swatch" style={{ background: 'var(--chart-1)' }} />Kitchen leftover</span>
          <strong>{formatKg(split.kitchenLeftoverKg)}</strong>
          <span className="small muted">{leftoverPct}% of waste — fix with better prep forecasts</span>
        </div>
        <div className="split-legend-item">
          <span className="small muted"><span className="swatch" style={{ background: 'var(--chart-4)' }} />Plate waste</span>
          <strong>{formatKg(split.plateWasteKg)}</strong>
          <span className="small muted">{100 - leftoverPct}% of waste — fix with menu & portion changes</span>
        </div>
      </div>
    </div>
  )
}
