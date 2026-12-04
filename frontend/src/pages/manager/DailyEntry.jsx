import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Save, HeartHandshake, Scale, Users, ChefHat, Trash2, CheckCircle2 } from 'lucide-react'
import client, { apiErrorMessage } from '../../api/client.js'
import { localIsoDate } from '../../utils/mealCutoff.js'
import { formatKg, formatPercent, titleCase } from '../../utils/format.js'
import { ErrorBox, EmptyState } from '../../components/StateViews.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import MealIcon from '../../components/MealIcon.jsx'
import StatGrid from '../../components/StatGrid.jsx'
import { useToast } from '../../context/ToastContext.jsx'

function todayIso() {
  return localIsoDate()
}

function NumberField({ label, value, onChange, step = '0.1', icon: Icon, hint }) {
  return (
    <div className="field">
      <label>{label}</label>
      <div className="input-icon">
        <Icon size={16} />
        <input type="number" min="0" step={step} value={value} onChange={(e) => onChange(e.target.value)} placeholder="0" />
      </div>
      {hint && <div className="small muted" style={{ marginTop: 4 }}>{hint}</div>}
    </div>
  )
}

export default function DailyEntry() {
  const toast = useToast()
  const [date, setDate] = useState(todayIso())
  const [meals, setMeals] = useState([])
  const [mealId, setMealId] = useState('')
  const [prepared, setPrepared] = useState('')
  const [studentsServed, setStudentsServed] = useState('')
  const [servedKg, setServedKg] = useState('')
  const [leftoverKg, setLeftoverKg] = useState('')
  const [plateWasteKg, setPlateWasteKg] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const [surplusOpen, setSurplusOpen] = useState(false)
  const [surplusDesc, setSurplusDesc] = useState('')
  const [surplusQty, setSurplusQty] = useState('')
  const [surplusMessage, setSurplusMessage] = useState('')

  async function loadMeals(forDate) {
    setError('')
    try {
      const res = await client.get('/manager/meals', { params: { date: forDate } })
      setMeals(res.data)
      setMealId(res.data.length > 0 ? String(res.data[0].mealId) : '')
      setResult(null)
    } catch (err) {
      setError(apiErrorMessage(err))
      setMeals([])
    }
  }

  useEffect(() => {
    loadMeals(date)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [date])

  async function handleSubmit(e) {
    e.preventDefault()
    setError('')
    if (!mealId) {
      setError('Select a meal first.')
      return
    }
    setSaving(true)
    try {
      const res = await client.post('/manager/daily-entry', {
        mealId: Number(mealId),
        preparedKg: Number(prepared || 0),
        studentsServed: Number(studentsServed || 0),
        servedKg: Number(servedKg || 0),
        leftoverKg: Number(leftoverKg || 0),
        plateWasteKg: Number(plateWasteKg || 0)
      })
      setResult(res.data)
      toast.success('Daily entry saved.')
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setSaving(false)
    }
  }

  async function handleReportSurplus(e) {
    e.preventDefault()
    setSurplusMessage('')
    const qty = Number(surplusQty)
    if (!surplusDesc.trim() || !qty || qty <= 0) {
      setSurplusMessage('Enter a description and a quantity greater than zero.')
      return
    }
    try {
      await client.post('/manager/donations', { description: surplusDesc.trim(), quantityKg: qty })
      toast.success('Surplus reported. NGOs have been notified.')
      setSurplusOpen(false)
      setSurplusDesc('')
      setSurplusQty('')
    } catch (err) {
      setSurplusMessage(apiErrorMessage(err))
    }
  }

  const selectedMeal = meals.find((m) => String(m.mealId) === mealId)

  // Live preview computed from what's typed — nothing is sent until "Save".
  const p = Number(prepared || 0)
  const waste = Number(leftoverKg || 0) + Number(plateWasteKg || 0)
  const wastePct = p > 0 ? (waste / p) * 100 : null
  const unaccounted = p > 0 ? p - Number(servedKg || 0) - Number(leftoverKg || 0) : null
  const perStudent = Number(studentsServed || 0) > 0 ? Number(servedKg || 0) / Number(studentsServed) : null

  return (
    <div>
      <h1>Daily food entry</h1>
      <p className="page-subtitle">Record prepared, served and waste quantities after each meal service.</p>

      <div className="panel">
        <div className="form-grid" style={{ alignItems: 'end' }}>
          <div className="field">
            <label>Date</label>
            <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          </div>
        </div>
        {meals.length === 0 ? (
          <EmptyState>No meals scheduled for this date.</EmptyState>
        ) : (
          <>
            <label>Meal</label>
            <div className="row" style={{ flexWrap: 'wrap', gap: 10 }}>
              {meals.map((m) => (
                <button
                  key={m.mealId}
                  type="button"
                  className={String(m.mealId) === mealId ? 'primary' : ''}
                  onClick={() => { setMealId(String(m.mealId)); setResult(null) }}
                >
                  {titleCase(m.mealType)}
                </button>
              ))}
            </div>
            {selectedMeal && (
              <div className="meal-items" style={{ marginTop: 14, marginBottom: 0 }}>
                <span className="row" style={{ flexWrap: 'wrap' }}>
                  <MealIcon type={selectedMeal.mealType} size={16} />
                  {selectedMeal.items.length === 0 ? 'Menu not published' : selectedMeal.items.map((i) => <span key={i.id ?? i.name} className="tag" style={{ marginBottom: 0 }}>{i.name}</span>)}
                </span>
              </div>
            )}
          </>
        )}
      </div>

      {meals.length > 0 && (
        <div className="panel-row">
          <div className="panel" style={{ flex: 2 }}>
            <h2>Quantities</h2>
            <form onSubmit={handleSubmit}>
              <div className="form-grid">
                <NumberField label="Prepared (kg)" value={prepared} onChange={setPrepared} icon={ChefHat} />
                <NumberField label="Students served" value={studentsServed} onChange={setStudentsServed} step="1" icon={Users} />
                <NumberField label="Served (kg)" value={servedKg} onChange={setServedKg} icon={Scale} />
                <NumberField label="Kitchen leftover (kg)" value={leftoverKg} onChange={setLeftoverKg} icon={Trash2} hint="Cooked but never served" />
                <NumberField label="Plate waste (kg)" value={plateWasteKg} onChange={setPlateWasteKg} icon={Trash2} hint="Served but not eaten" />
              </div>
              {error && <ErrorBox message={error} />}
              <div className="form-actions">
                <button type="submit" className="primary" disabled={saving}>
                  <Save size={15} /> {saving ? 'Saving…' : 'Save daily entry'}
                </button>
              </div>
            </form>
          </div>

          <div className="panel" style={{ flex: 1, minWidth: 260 }}>
            <h2>Live check</h2>
            <StatGrid
              items={[
                { label: 'Total waste', value: formatKg(waste), tone: 'red' },
                { label: 'Waste % of prepared', value: wastePct == null ? '—' : formatPercent(wastePct), tone: wastePct != null && wastePct > 10 ? 'red' : 'green' },
                { label: 'Served / student', value: perStudent == null ? '—' : formatKg(perStudent), tone: 'sky' }
              ]}
            />
            {unaccounted != null && Math.abs(unaccounted) > 0.05 && (
              <p className="small" style={{ color: unaccounted < 0 ? 'var(--red)' : 'var(--amber)', fontWeight: 600, margin: 0 }}>
                {unaccounted < 0
                  ? `Served + leftover is ${formatKg(-unaccounted)} more than prepared — double-check the numbers.`
                  : `${formatKg(unaccounted)} of prepared food isn't accounted for as served or leftover.`}
              </p>
            )}
            {p === 0 && <p className="small muted" style={{ margin: 0 }}>Start typing quantities to see the waste figures before you save.</p>}
          </div>
        </div>
      )}

      {result && (
        <div className="panel">
          <div className="panel-header">
            <h2 className="row"><CheckCircle2 size={18} color="var(--green)" /> Predicted vs actual</h2>
            {result.risk && <RiskBadge risk={result.risk} />}
          </div>
          <StatGrid
            items={[
              { label: 'Prepared', value: result.preparedKg, format: formatKg, tone: 'sky' },
              { label: 'Served', value: result.servedKg, format: formatKg, tone: 'accent' },
              { label: 'Waste', value: result.wasteKg, format: formatKg, tone: 'red' },
              { label: 'Actual attendance', value: result.actualAttendance, format: (v) => `${Math.round(v)}`, sub: 'students', tone: 'violet' },
              {
                label: 'Predicted attendance',
                value: result.predictedAttendance ?? '—',
                sub: result.predictedAttendance != null && result.actualAttendance
                  ? `${Math.abs(Math.round(((result.actualAttendance - result.predictedAttendance) / result.predictedAttendance) * 100))}% ${result.actualAttendance >= result.predictedAttendance ? 'above' : 'below'} forecast`
                  : null,
                tone: 'amber'
              }
            ]}
          />
          <div className="form-actions">
            <button onClick={() => setSurplusOpen((v) => !v)}><HeartHandshake size={15} /> Report surplus</button>
            <Link to="/manager/donations"><button className="ghost">View donations</button></Link>
          </div>
          {surplusOpen && (
            <form onSubmit={handleReportSurplus} style={{ marginTop: 14 }}>
              <div className="form-grid">
                <div className="field">
                  <label>Description</label>
                  <input value={surplusDesc} onChange={(e) => setSurplusDesc(e.target.value)} placeholder="e.g. Surplus rice and dal" />
                </div>
                <div className="field">
                  <label>Quantity (kg)</label>
                  <input type="number" min="0" step="0.5" value={surplusQty} onChange={(e) => setSurplusQty(e.target.value)} />
                </div>
              </div>
              <div className="form-actions" style={{ marginTop: 4 }}>
                <button type="submit" className="primary">Notify NGOs</button>
              </div>
            </form>
          )}
          {surplusMessage && <ErrorBox message={surplusMessage} />}
        </div>
      )}
    </div>
  )
}
