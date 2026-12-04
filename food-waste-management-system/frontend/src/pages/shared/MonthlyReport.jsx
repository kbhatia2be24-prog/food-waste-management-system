import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import OverviewKpis from '../../components/OverviewKpis.jsx'
import ImpactPanel from '../../components/ImpactPanel.jsx'
import { MonthlyWasteTrendChart, PredictedVsActualChart } from '../../components/AnalyticsCharts.jsx'
import { formatKg, formatNumber } from '../../utils/format.js'
import { useAuth } from '../../context/AuthContext.jsx'
import { localIsoDate } from '../../utils/mealCutoff.js'
import BrandMark from '../../components/BrandMark.jsx'
import { ChevronLeft, ChevronRight, Printer, HeartHandshake, PackageCheck } from 'lucide-react'

function shiftMonth(value, delta) {
  const [y, m] = value.split('-').map(Number)
  const d = new Date(y, m - 1 + delta, 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

function monthLabel(value) {
  const [y, m] = value.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString('en-IN', { month: 'long', year: 'numeric' })
}

function currentMonthValue() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

export default function MonthlyReport({ scope }) {
  const { user } = useAuth()
  const [month, setMonth] = useState(currentMonthValue())
  const [data, setData] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    setData(null)
    const [year, m] = month.split('-').map(Number)
    const start = `${month}-01`
    const end = localIsoDate(new Date(year, m, 0))

    try {
      const prefix = scope === 'admin' ? '/admin' : '/manager'
      const overviewParams = { start, end }
      const [overviewRes, monthlyRes, pvaRes, donationsRes] = await Promise.all([
        client.get(scope === 'admin' ? '/admin/overview' : '/manager/analytics/overview', { params: overviewParams }),
        client.get(`${prefix}/analytics/monthly-trend`),
        scope === 'admin'
          ? client.get('/admin/analytics/predicted-vs-actual', { params: { days: 30 } })
          : client.get('/manager/analytics/predicted-vs-actual'),
        client.get(`${prefix}/donations`)
      ])

      const overview = scope === 'admin' ? overviewRes.data.combined : overviewRes.data
      const impact = scope === 'admin' ? overviewRes.data.impact : null

      const monthDonations = donationsRes.data.filter((d) => d.createdAt && d.createdAt.slice(0, 7) === month)
      const completed = monthDonations.filter((d) => d.status === 'COMPLETED')
      const totalKg = completed.reduce((sum, d) => sum + d.quantityKg, 0)

      setData({
        overview,
        impact,
        monthlyTrend: monthlyRes.data,
        predictedVsActual: pvaRes.data,
        donationsCount: monthDonations.length,
        donationsCompletedKg: totalKg
      })
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [month])

  return (
    <div>
      <div className="no-print">
        <h1>Monthly report</h1>
        <p className="page-subtitle">A printable summary for a single month{scope === 'admin' ? ' and mess selection' : ''}.</p>
        {error && <ErrorBox message={error} />}
        <div className="panel">
          <div className="spread">
            <div className="row">
              <button className="icon-button" onClick={() => setMonth((v) => shiftMonth(v, -1))} aria-label="Previous month"><ChevronLeft size={18} /></button>
              <input type="month" value={month} max={currentMonthValue()} onChange={(e) => e.target.value && setMonth(e.target.value)} aria-label="Month" />
              <button className="icon-button" disabled={month >= currentMonthValue()} onClick={() => setMonth((v) => shiftMonth(v, 1))} aria-label="Next month"><ChevronRight size={18} /></button>
            </div>
            <button className="primary" onClick={() => window.print()} disabled={data === null}><Printer size={15} /> Print / save as PDF</button>
          </div>
        </div>
      </div>

      {data === null ? (
        <LoadingState label="Loading report…" />
      ) : (
        <div>
          <div className="print-only print-header">
            <div className="row"><BrandMark size={34} /><strong style={{ fontFamily: 'var(--font-display)', fontSize: 18 }}>FWMS · Monthly report</strong></div>
            <span className="small muted">Generated {new Date().toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })}</span>
          </div>
          <h1 style={{ marginBottom: 18 }}>{scope === 'admin' ? 'All messes' : user?.messName} <span className="text-gradient">· {monthLabel(month)}</span></h1>
          {data.impact && <ImpactPanel impact={data.impact} />}
          <OverviewKpis overview={data.overview} />

          <div className="panel-row">
            <div className="chart-panel">
              <h2>12-month waste trend</h2>
              <MonthlyWasteTrendChart data={data.monthlyTrend} />
            </div>
            <div className="chart-panel">
              <h2>Predicted vs actual attendance</h2>
              <PredictedVsActualChart data={data.predictedVsActual} />
            </div>
          </div>

          <h2 style={{ marginTop: 4 }}>Donations this month</h2>
          <div className="kpi-row">
            <div className="kpi tone-violet">
              <div className="kpi-head"><div className="kpi-label">Donations reported</div><div className="kpi-icon"><HeartHandshake size={17} /></div></div>
              <div className="kpi-value">{formatNumber(data.donationsCount)}</div>
            </div>
            <div className="kpi tone-green">
              <div className="kpi-head"><div className="kpi-label">Completed (kg donated)</div><div className="kpi-icon"><PackageCheck size={17} /></div></div>
              <div className="kpi-value">{formatKg(data.donationsCompletedKg)}</div>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
