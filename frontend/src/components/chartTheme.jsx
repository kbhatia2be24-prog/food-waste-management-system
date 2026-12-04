// Shared Recharts styling. Colours are CSS variables so charts follow the light/dark theme
// without re-rendering — the browser resolves var() inside SVG paint properties.
export const COLORS = {
  c1: 'var(--chart-1)',
  c2: 'var(--chart-2)',
  c3: 'var(--chart-3)',
  c4: 'var(--chart-4)',
  c5: 'var(--chart-5)',
  grid: 'var(--chart-grid)',
  axis: 'var(--chart-axis)'
}

export const SERIES = [COLORS.c1, COLORS.c2, COLORS.c3, COLORS.c4, COLORS.c5]

export const gridProps = { strokeDasharray: '4 6', stroke: COLORS.grid, vertical: false }

export const axisProps = {
  tick: { fontSize: 12, fill: COLORS.axis },
  axisLine: false,
  tickLine: false,
  tickMargin: 8
}

export const tooltipProps = {
  cursor: { stroke: 'var(--accent)', strokeOpacity: 0.35, strokeDasharray: '4 4' },
  wrapperStyle: { outline: 'none' },
  itemStyle: { color: 'var(--text)', fontSize: 12.5, padding: '1px 0' },
  labelStyle: { color: 'var(--text)', fontWeight: 650 }
}

export const barTooltipProps = {
  ...tooltipProps,
  cursor: { fill: 'var(--accent-soft)' }
}

export const legendProps = {
  iconType: 'circle',
  iconSize: 8,
  wrapperStyle: { fontSize: 12.5, paddingTop: 8 }
}

/** Vertical fade gradient for area fills. Call as a function inside the chart — Recharts drops unknown child components. */
export function AreaGradient({ id, color, opacity = 0.32 }) {
  return (
    <defs>
      <linearGradient id={id} x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" style={{ stopColor: color, stopOpacity: opacity }} />
        <stop offset="95%" style={{ stopColor: color, stopOpacity: 0 }} />
      </linearGradient>
    </defs>
  )
}

/** Horizontal gradient for bars. */
export function BarGradient({ id, from, to, vertical = false }) {
  return (
    <defs>
      <linearGradient id={id} x1="0" y1="0" x2={vertical ? '0' : '1'} y2={vertical ? '1' : '0'}>
        <stop offset="0%" style={{ stopColor: from, stopOpacity: 0.95 }} />
        <stop offset="100%" style={{ stopColor: to, stopOpacity: 0.75 }} />
      </linearGradient>
    </defs>
  )
}
