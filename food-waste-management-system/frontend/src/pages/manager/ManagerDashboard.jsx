import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { formatDate, formatKg, titleCase } from '../../utils/format.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import FactorsPanel from '../../components/FactorsPanel.jsx'
import MealIcon from '../../components/MealIcon.jsx'
import StatGrid from '../../components/StatGrid.jsx'
import { Sparkles, Lightbulb, Cpu, ShieldAlert } from 'lucide-react'

const WEATHER_OPTIONS = ['SUNNY', 'RAINY', 'HOT', 'COLD']
const EVENT_OPTIONS = ['NONE', 'HOLIDAY', 'EXAM', 'BREAK']

function PredictionForm({ meal, existing, onResult }) {
  const [weather, setWeather] = useState(meal.weather)
  const [eventType, setEventType] = useState(meal.eventType)
  const [registered, setRegistered] = useState('')
  const [bookings, setBookings] = useState('')
  const [previousAttendance, setPreviousAttendance] = useState('')
  const [plannedKg, setPlannedKg] = useState('')
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')
  const [result, setResult] = useState(existing || null)

  async function handleSubmit(e) {
    e.preventDefault()
    setError('')
    setLoading(true)
    try {
      const res = await client.post('/manager/predictions/request', {
        mealId: meal.mealId,
        weather,
        eventType,
        registered: registered === '' ? null : Number(registered),
        bookings: bookings === '' ? null : Number(bookings),
        previousAttendance: previousAttendance === '' ? null : Number(previousAttendance),
        plannedKg: plannedKg === '' ? null : Number(plannedKg)
      })
      setResult(res.data)
      onResult && onResult(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <form onSubmit={handleSubmit}>
        <div className="form-grid">
          <div className="field">
            <label>Weather</label>
            <select value={weather} onChange={(e) => setWeather(e.target.value)}>
              {WEATHER_OPTIONS.map((w) => <option key={w} value={w}>{titleCase(w)}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Event</label>
            <select value={eventType} onChange={(e) => setEventType(e.target.value)}>
              {EVENT_OPTIONS.map((ev) => <option key={ev} value={ev}>{titleCase(ev)}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Registered students</label>
            <input type="number" min="0" value={registered} onChange={(e) => setRegistered(e.target.value)} placeholder="Mess default" />
          </div>
          <div className="field">
            <label>Bookings so far</label>
            <input type="number" min="0" value={bookings} onChange={(e) => setBookings(e.target.value)} placeholder="Optional" />
          </div>
          <div className="field">
            <label>Previous attendance</label>
            <input type="number" min="0" value={previousAttendance} onChange={(e) => setPreviousAttendance(e.target.value)} placeholder="Auto from history" />
          </div>
          <div className="field">
            <label>Planned preparation (kg)</label>
            <input type="number" min="0" step="0.5" value={plannedKg} onChange={(e) => setPlannedKg(e.target.value)} placeholder="Auto from history" />
          </div>
        </div>
        {error && <ErrorBox message={error} />}
        <div className="form-actions">
          <button type="submit" className="primary" disabled={loading}>
            <Sparkles size={15} /> {loading ? 'Requesting…' : 'Request prediction'}
          </button>
        </div>
      </form>

      {result && (
        <div className="result-card">
          <div className="spread" style={{ marginBottom: 4 }}>
            <strong className="row"><Sparkles size={16} color="var(--accent)" /> Prediction result</strong>
            <div className="row">
              <span className={`badge ${result.source === 'MODEL' ? 'badge-tone-accent' : 'badge-tone-amber'}`}>
                {result.source === 'MODEL' ? <Cpu size={11} /> : <ShieldAlert size={11} />} {titleCase(result.source)}
              </span>
              <RiskBadge risk={result.risk} />
            </div>
          </div>
          <StatGrid
            items={[
              { label: 'Predicted attendance', value: result.predictedAttendance, format: (v) => `${Math.round(v)}`, sub: 'students', tone: 'accent' },
              { label: 'Recommended', value: result.recommendedKg, format: formatKg, tone: 'sky' },
              { label: 'Expected waste', value: result.expectedWasteKg, format: formatKg, tone: 'red' },
              { label: 'Vs planned', value: result.reductionPercent, format: (v) => `${Number(v).toFixed(1)}%`, sub: `less than ${formatKg(result.baselineKg)}`, tone: 'green' }
            ]}
          />
          {result.message && <p className="result-message"><Lightbulb size={16} />{result.message}</p>}

          {(result.factors?.length > 0 || result.rangeLow != null) && (
            <div style={{ marginTop: 16, paddingTop: 14, borderTop: '1px solid var(--border)' }}>
              <h3>Why this number</h3>
              <FactorsPanel
                factors={result.factors}
                rangeLow={result.rangeLow}
                rangeHigh={result.rangeHigh}
                predictedAttendance={result.predictedAttendance}
              />
            </div>
          )}
        </div>
      )}
    </div>
  )
}

export default function ManagerDashboard() {
  const [meals, setMeals] = useState(null)
  const [predictionsByMeal, setPredictionsByMeal] = useState({})
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const [mealsRes, predsRes] = await Promise.all([
        client.get('/manager/dashboard/tomorrow'),
        client.get('/manager/predictions/recent')
      ])
      setMeals(mealsRes.data)
      const map = {}
      predsRes.data.forEach((p) => {
        if (!map[p.mealId]) map[p.mealId] = p
      })
      setPredictionsByMeal(map)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
  }, [])

  if (error && meals === null) return <ErrorBox message={error} />
  if (meals === null) return <LoadingState label="Loading tomorrow's meals…" />

  return (
    <div>
      <h1>Tomorrow's meals</h1>
      <p className="page-subtitle">Review the plan and request a fresh prediction before finalizing preparation quantities.</p>
      {error && <ErrorBox message={error} />}
      {meals.length === 0 && <EmptyState>No meals scheduled for tomorrow yet. Add menus from the Menu page.</EmptyState>}
      {meals.map((meal) => (
        <div className="panel" key={meal.mealId}>
          <div className="meal-card-header">
            <span className="meal-card-title"><MealIcon type={meal.mealType} size={18} />{titleCase(meal.mealType)} <span className="muted small" style={{ fontWeight: 500 }}>· {formatDate(meal.mealDate)}</span></span>
            {predictionsByMeal[meal.mealId] ? <RiskBadge risk={predictionsByMeal[meal.mealId].risk} /> : <span className="badge badge-unknown">Not predicted yet</span>}
          </div>
          <div className="meal-items">
            {meal.items.length === 0 ? 'Menu not published yet.' : meal.items.map((i) => <span key={i.id ?? i.name} className="tag">{i.name}</span>)}
          </div>
          <PredictionForm meal={meal} existing={predictionsByMeal[meal.mealId]} />
        </div>
      ))}
    </div>
  )
}
