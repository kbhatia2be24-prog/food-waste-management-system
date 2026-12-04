import { useEffect, useRef, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { formatKg, titleCase } from '../../utils/format.js'
import { LoadingState, ErrorBox, EmptyState } from '../../components/StateViews.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import FactorsPanel from '../../components/FactorsPanel.jsx'
import { useToast } from '../../context/ToastContext.jsx'
import StatGrid from '../../components/StatGrid.jsx'
import { Check, FileText, Save, Lightbulb, Sun, CloudRain, Thermometer, Snowflake } from 'lucide-react'

const WEATHER_OPTIONS = ['SUNNY', 'RAINY', 'HOT', 'COLD']
const EVENT_OPTIONS = ['NONE', 'HOLIDAY', 'EXAM', 'BREAK']
const WEATHER_ICON = { SUNNY: Sun, RAINY: CloudRain, HOT: Thermometer, COLD: Snowflake }
const TABLE_I_DISHES = ['Paneer Butter Masala', 'Dal Makhani', 'Rice']

export default function WhatIfSimulator() {
  const [meals, setMeals] = useState(null)
  const [foodItems, setFoodItems] = useState([])
  const [mealId, setMealId] = useState('')
  const [weather, setWeather] = useState('SUNNY')
  const [eventType, setEventType] = useState('NONE')
  const [registered, setRegistered] = useState(800)
  const [bookings, setBookings] = useState(600)
  const [previousAttendance, setPreviousAttendance] = useState(580)
  const [plannedKg, setPlannedKg] = useState(170)
  const [selectedDishes, setSelectedDishes] = useState([])
  const [result, setResult] = useState(null)
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const debounceRef = useRef(null)
  const toast = useToast()

  async function loadInitial() {
    setError('')
    try {
      const [mealsRes, itemsRes] = await Promise.all([
        client.get('/manager/menu'),
        client.get('/manager/food-items')
      ])
      setMeals(mealsRes.data)
      setFoodItems(itemsRes.data)
      if (mealsRes.data.length > 0) {
        setMealId(String(mealsRes.data[0].mealId))
        setSelectedDishes(mealsRes.data[0].items.map((i) => i.id))
      }
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    loadInitial()
  }, [])

  function menuPopularityOverride() {
    if (selectedDishes.length === 0) return null
    const items = foodItems.filter((f) => selectedDishes.includes(f.id))
    if (items.length === 0) return null
    return items.reduce((sum, f) => sum + f.popularity, 0) / items.length
  }

  async function runSimulation() {
    if (!mealId) return
    setLoading(true)
    setError('')
    try {
      const res = await client.post('/manager/predictions/simulate', {
        mealId: Number(mealId),
        weather,
        eventType,
        registered: Number(registered),
        bookings: Number(bookings),
        previousAttendance: Number(previousAttendance),
        plannedKg: Number(plannedKg),
        menuPopularity: menuPopularityOverride()
      })
      setResult(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    if (!mealId) return
    if (debounceRef.current) clearTimeout(debounceRef.current)
    debounceRef.current = setTimeout(runSimulation, 400)
    return () => clearTimeout(debounceRef.current)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [mealId, weather, eventType, registered, bookings, previousAttendance, plannedKg, selectedDishes])

  function applyTableIPreset() {
    const dinner = (meals || []).find((m) => m.mealType === 'DINNER' && new Date(m.mealDate).getDay() === 4)
      || (meals || []).find((m) => m.mealType === 'DINNER')
    if (dinner) {
      setMealId(String(dinner.mealId))
    }
    setWeather('RAINY')
    setEventType('NONE')
    setRegistered(800)
    setBookings(600)
    setPreviousAttendance(580)
    setPlannedKg(170)
    const matchingIds = foodItems.filter((f) => TABLE_I_DISHES.includes(f.name)).map((f) => f.id)
    setSelectedDishes(matchingIds.length > 0 ? matchingIds : selectedDishes)
  }

  async function saveAsPlan() {
    if (!mealId) return
    setSaving(true)
    try {
      await client.post('/manager/predictions/request', {
        mealId: Number(mealId),
        weather,
        eventType,
        registered: Number(registered),
        bookings: Number(bookings),
        previousAttendance: Number(previousAttendance),
        plannedKg: Number(plannedKg),
        menuPopularity: menuPopularityOverride()
      })
      toast.success('Saved as the plan for this meal.')
    } catch (err) {
      toast.error(apiErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  function toggleDish(id) {
    setSelectedDishes((prev) => (prev.includes(id) ? prev.filter((d) => d !== id) : [...prev, id]))
  }

  if (error && meals === null) return <ErrorBox message={error} />
  if (meals === null) return <LoadingState label="Loading simulator…" />

  const selectedMeal = meals.find((m) => String(m.mealId) === mealId)

  return (
    <div>
      <h1>What-if simulator</h1>
      <p className="page-subtitle">Adjust the inputs and see the prediction update live, before committing to a plan.</p>
      {error && <ErrorBox message={error} />}
      {meals.length === 0 && <EmptyState>No upcoming meals to simulate. Add menus from the Menu page first.</EmptyState>}

      {meals.length > 0 && (
        <div className="panel-row">
          <div className="panel" style={{ flex: 2 }}>
            <div className="panel-header">
              <h2>Inputs</h2>
              <button onClick={applyTableIPreset}><FileText size={15} /> Report Table I example</button>
            </div>

            <div className="form-grid">
              <div className="field">
                <label>Meal</label>
                <select value={mealId} onChange={(e) => setMealId(e.target.value)}>
                  {meals.map((m) => (
                    <option key={m.mealId} value={m.mealId}>
                      {m.mealDate} — {titleCase(m.mealType)}
                    </option>
                  ))}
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
                <input type="number" min="0" value={registered} onChange={(e) => setRegistered(e.target.value)} />
              </div>
              <div className="field">
                <label>Previous attendance</label>
                <input type="number" min="0" value={previousAttendance} onChange={(e) => setPreviousAttendance(e.target.value)} />
              </div>
              <div className="field">
                <label>Planned preparation (kg)</label>
                <input type="number" min="0" step="0.5" value={plannedKg} onChange={(e) => setPlannedKg(e.target.value)} />
              </div>
            </div>

            <div className="field">
              <label>Weather</label>
              <div className="row" style={{ flexWrap: 'wrap', gap: 8 }}>
                {WEATHER_OPTIONS.map((w) => {
                  const Icon = WEATHER_ICON[w]
                  return (
                    <button key={w} type="button" className={weather === w ? 'primary' : ''} onClick={() => setWeather(w)}>
                      <Icon size={15} /> {titleCase(w)}
                    </button>
                  )
                })}
              </div>
            </div>

            <div className="field">
              <label className="spread"><span>Bookings so far</span><strong style={{ color: 'var(--accent)', fontSize: 14 }}>{bookings} / {registered}</strong></label>
              <input
                type="range" min="0" max={registered || 1000} step="10"
                value={bookings} onChange={(e) => setBookings(e.target.value)}
                style={{ width: '100%' }}
              />
            </div>

            <div className="field">
              <label>Menu dishes</label>
              <div>
                {foodItems.map((item) => {
                  const on = selectedDishes.includes(item.id)
                  return (
                    <label key={item.id} className={`dish-chip ${on ? 'selected' : ''}`}>
                      <input type="checkbox" checked={on} onChange={() => toggleDish(item.id)} />
                      {on && <Check size={13} />}
                      {item.name}
                    </label>
                  )
                })}
              </div>
            </div>

            <div className="form-actions">
              <button className="primary" disabled={saving || !result} onClick={saveAsPlan}>
                <Save size={15} /> {saving ? 'Saving…' : 'Save as plan'}
              </button>
            </div>
          </div>

          <div className="panel" style={{ flex: 1, minWidth: 300, position: 'sticky', top: 'calc(var(--topbar-h) + 16px)', alignSelf: 'flex-start' }}>
            <div className="panel-header">
              <h2 className="row">Live result {loading && <span className="spinner" />}</h2>
              {result && <RiskBadge risk={result.risk} />}
            </div>
            {loading && !result && <LoadingState label="Simulating…" compact />}
            {result && (
              <div style={{ opacity: loading ? 0.6 : 1, transition: 'opacity 0.2s' }}>
                <div className="small muted" style={{ fontWeight: 600 }}>{selectedMeal ? `${titleCase(selectedMeal.mealType)} · ${selectedMeal.mealDate}` : ''}</div>
                <StatGrid
                  items={[
                    { label: 'Predicted attendance', value: result.predictedAttendance, format: (v) => `${Math.round(v)}`, sub: 'students', tone: 'accent' },
                    { label: 'Recommended', value: result.recommendedKg, format: formatKg, tone: 'sky' },
                    { label: 'Expected waste', value: result.expectedWasteKg, format: formatKg, tone: 'red' },
                    { label: 'Vs planned', value: result.reductionPercent, format: (v) => `${Number(v).toFixed(1)}%`, sub: `of ${formatKg(Number(plannedKg))} planned`, tone: 'green' }
                  ]}
                />
                {result.message && <p className="result-message"><Lightbulb size={16} />{result.message}</p>}
                <h3 style={{ marginTop: 18 }}>Why this number</h3>
                <FactorsPanel
                  factors={result.factors}
                  rangeLow={result.rangeLow}
                  rangeHigh={result.rangeHigh}
                  predictedAttendance={result.predictedAttendance}
                />
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  )
}
