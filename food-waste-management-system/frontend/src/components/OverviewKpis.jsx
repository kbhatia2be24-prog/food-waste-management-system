import { TrendingDown, TrendingUp, Minus, ChefHat, Utensils, Trash2, Percent, IndianRupee, Sprout } from 'lucide-react'
import { formatINR, formatKg, formatPercent } from '../utils/format.js'
import { AnimatedNumber } from '../lib/motion.jsx'
import Sparkline from './Sparkline.jsx'

function deltaPercent(current, previous) {
  if (previous === 0 || previous === undefined || previous === null) return null
  return ((current - previous) / Math.abs(previous)) * 100
}

// lowerIsBetter=true means a falling value is the "good" (green) direction — true for waste metrics.
function Delta({ current, previous, lowerIsBetter = true }) {
  const delta = deltaPercent(current, previous)
  if (delta === null || Number.isNaN(delta)) return null
  const rising = delta > 0.5
  const falling = delta < -0.5
  const good = lowerIsBetter ? falling : rising
  const bad = lowerIsBetter ? rising : falling
  const tone = good ? 'good' : bad ? 'bad' : 'neutral'
  const Icon = rising ? TrendingUp : falling ? TrendingDown : Minus
  return (
    <div className={`kpi-delta ${tone}`} title="Compared with the previous period of the same length">
      <Icon size={13} />
      <span>{Math.abs(delta).toFixed(1)}% vs prev.</span>
    </div>
  )
}

function Kpi({ label, icon: Icon, tone, children }) {
  return (
    <div className={`kpi tone-${tone}`}>
      <div className="kpi-head">
        <div className="kpi-label">{label}</div>
        <div className="kpi-icon"><Icon size={17} /></div>
      </div>
      {children}
    </div>
  )
}

export default function OverviewKpis({ overview, previous, series }) {
  if (!overview) return null
  const sparkData = series ? series.map((p) => ({ value: p.value })) : null

  return (
    <div className="kpi-row">
      <Kpi label="Prepared" icon={ChefHat} tone="sky">
        <div className="kpi-value"><AnimatedNumber value={overview.preparedKg} format={formatKg} /></div>
        {previous && <Delta current={overview.preparedKg} previous={previous.preparedKg} lowerIsBetter={false} />}
      </Kpi>
      <Kpi label="Served" icon={Utensils} tone="accent">
        <div className="kpi-value"><AnimatedNumber value={overview.servedKg} format={formatKg} /></div>
        {previous && <Delta current={overview.servedKg} previous={previous.servedKg} lowerIsBetter={false} />}
      </Kpi>
      <Kpi label="Wasted" icon={Trash2} tone="red">
        <div className="kpi-value"><AnimatedNumber value={overview.wastedKg} format={formatKg} /></div>
        {previous && <Delta current={overview.wastedKg} previous={previous.wastedKg} />}
        {sparkData && <div className="kpi-sparkline"><Sparkline data={sparkData} color="var(--red)" /></div>}
      </Kpi>
      <Kpi label="Waste percent" icon={Percent} tone="amber">
        <div className="kpi-value"><AnimatedNumber value={overview.wastePercent} format={(v) => formatPercent(v)} /></div>
        {previous && <Delta current={overview.wastePercent} previous={previous.wastePercent} />}
      </Kpi>
      <Kpi label="Cost of waste" icon={IndianRupee} tone="violet">
        <div className="kpi-value"><AnimatedNumber value={overview.wasteCostInr} format={formatINR} /></div>
        {previous && <Delta current={overview.wasteCostInr} previous={previous.wasteCostInr} />}
      </Kpi>
      <Kpi label="Since go-live" icon={Sprout} tone="green">
        <div className="kpi-value"><AnimatedNumber value={overview.wasteReductionPercent} format={(v) => formatPercent(v)} /></div>
        <div className="kpi-delta neutral">
          {formatKg(overview.wastePerStudentBeforeKg)} → {formatKg(overview.wastePerStudentAfterKg)} / student
        </div>
      </Kpi>
    </div>
  )
}
