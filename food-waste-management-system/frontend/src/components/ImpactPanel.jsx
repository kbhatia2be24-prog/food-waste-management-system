import { Leaf, IndianRupee, UtensilsCrossed, TrendingDown, Sparkles } from 'lucide-react'
import { formatINR, formatKg, formatNumber, formatPercent } from '../utils/format.js'
import { AnimatedNumber } from '../lib/motion.jsx'

export default function ImpactPanel({ impact, compact }) {
  if (!impact) return null

  return (
    <div className="impact-panel">
      <div className="impact-panel-header">
        <div>
          <div className="hero-eyebrow" style={{ color: 'var(--accent)', marginBottom: 6 }}><Sparkles size={13} /> Impact since go-live</div>
          <h2 style={{ margin: 0, fontSize: 18 }}>Every kilo not wasted adds up</h2>
          <p className="muted small" style={{ margin: '4px 0 0' }}>
            Measured against the pre-go-live baseline ({formatKg(impact.wastePerStudentBeforeKg)}/student → {formatKg(impact.wastePerStudentAfterKg)}/student)
          </p>
        </div>
        <div style={{ textAlign: 'right' }}>
          <div className="impact-hero-value"><AnimatedNumber value={impact.wasteReductionPercent} format={(v) => formatPercent(v)} /></div>
          <div className="muted small" style={{ fontWeight: 600, marginTop: 4 }}>waste reduction</div>
        </div>
      </div>
      <div className="impact-grid">
        <div className="impact-metric">
          <div className="impact-metric-label"><TrendingDown size={14} /> Food saved</div>
          <div className="impact-metric-value"><AnimatedNumber value={impact.foodSavedKg} format={formatKg} /></div>
        </div>
        <div className="impact-metric">
          <div className="impact-metric-label" title={`Using ${impact.co2eFactorKgPerKg} kg CO2e per kg of food waste, per the FAO food-waste footprint report`}>
            <Leaf size={14} /> CO₂e avoided
          </div>
          <div className="impact-metric-value"><AnimatedNumber value={impact.co2eAvoidedKg} format={formatKg} /></div>
          <div className="impact-metric-sub">FAO factor: {impact.co2eFactorKgPerKg} kg CO₂e / kg</div>
        </div>
        {!compact && (
          <div className="impact-metric">
            <div className="impact-metric-label"><UtensilsCrossed size={14} /> Meals-worth donated</div>
            <div className="impact-metric-value"><AnimatedNumber value={impact.mealsDonatedEquivalent} format={(v) => formatNumber(v)} /></div>
          </div>
        )}
        <div className="impact-metric">
          <div className="impact-metric-label"><IndianRupee size={14} /> Money saved</div>
          <div className="impact-metric-value"><AnimatedNumber value={impact.moneySavedInr} format={formatINR} /></div>
        </div>
      </div>
    </div>
  )
}
