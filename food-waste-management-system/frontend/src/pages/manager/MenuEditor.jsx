import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { formatDate, formatKg, titleCase } from '../../utils/format.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import MealIcon from '../../components/MealIcon.jsx'
import { Check, Save, Wand2, TrendingDown, TrendingUp, RotateCcw, ChevronLeft, ChevronRight } from 'lucide-react'

function ImpactPreview({ preview }) {
  if (!preview) return null
  const delta = preview.proposed.expectedWasteKg - preview.current.expectedWasteKg
  return (
    <div className="result-card">
      <h3>Menu impact preview</h3>
      <table>
        <thead>
          <tr>
            <th></th>
            <th className="num">Current menu</th>
            <th className="num">New menu</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td>Predicted attendance</td>
            <td className="num">{preview.current.predictedAttendance}</td>
            <td className="num">{preview.proposed.predictedAttendance}</td>
          </tr>
          <tr>
            <td>Expected waste</td>
            <td className="num">{formatKg(preview.current.expectedWasteKg)}</td>
            <td className="num">{formatKg(preview.proposed.expectedWasteKg)}</td>
          </tr>
          <tr>
            <td>Risk</td>
            <td className="num"><RiskBadge risk={preview.current.risk} /></td>
            <td className="num"><RiskBadge risk={preview.proposed.risk} /></td>
          </tr>
        </tbody>
      </table>
      <p className="result-message" style={{ background: delta > 0 ? 'var(--red-soft)' : 'var(--green-soft)' }}>
        {delta > 0 ? <TrendingUp size={16} color="var(--red)" /> : <TrendingDown size={16} color="var(--green)" />}
        {delta > 0
          ? `The new menu is expected to waste ${formatKg(Math.abs(delta))} more than the current menu.`
          : `The new menu is expected to waste ${formatKg(Math.abs(delta))} less than the current menu.`}
      </p>
    </div>
  )
}

export default function MenuEditor() {
  const [meals, setMeals] = useState(null)
  const [foodItems, setFoodItems] = useState([])
  const [selections, setSelections] = useState({})
  const [error, setError] = useState('')
  const [savingId, setSavingId] = useState(null)
  const [savedId, setSavedId] = useState(null)
  const [previewingId, setPreviewingId] = useState(null)
  const [previews, setPreviews] = useState({})
  const [activeDate, setActiveDate] = useState(null)

  async function load() {
    setError('')
    try {
      const [mealsRes, itemsRes] = await Promise.all([
        client.get('/manager/menu'),
        client.get('/manager/food-items')
      ])
      setMeals(mealsRes.data)
      setFoodItems(itemsRes.data)
      const initial = {}
      mealsRes.data.forEach((m) => {
        initial[m.mealId] = m.items.map((i) => i.id)
      })
      setSelections(initial)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
  }, [])

  function toggleItem(mealId, itemId) {
    setSelections((prev) => {
      const current = prev[mealId] || []
      const next = current.includes(itemId) ? current.filter((id) => id !== itemId) : [...current, itemId]
      return { ...prev, [mealId]: next }
    })
    setPreviews((prev) => ({ ...prev, [mealId]: null }))
  }

  async function save(mealId) {
    setSavingId(mealId)
    setSavedId(null)
    setError('')
    try {
      const ids = selections[mealId] || []
      await client.put(`/manager/menu/${mealId}`, { foodItemIds: ids })
      // Treat the saved selection as the new baseline so "Unsaved changes" clears.
      setMeals((prev) => prev.map((m) => (m.mealId === mealId
        ? { ...m, items: foodItems.filter((f) => ids.includes(f.id)).map((f) => ({ id: f.id, name: f.name })) }
        : m)))
      setSavedId(mealId)
      setPreviews((prev) => ({ ...prev, [mealId]: null }))
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setSavingId(null)
    }
  }

  async function previewImpact(mealId) {
    setPreviewingId(mealId)
    setError('')
    try {
      const res = await client.post(`/manager/menu/${mealId}/impact-preview`, { newFoodItemIds: selections[mealId] || [] })
      setPreviews((prev) => ({ ...prev, [mealId]: res.data }))
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setPreviewingId(null)
    }
  }

  if (error && meals === null) return <ErrorBox message={error} />
  if (meals === null) return <LoadingState label="Loading menus…" />

  const byDate = meals.reduce((acc, meal) => {
    acc[meal.mealDate] = acc[meal.mealDate] || []
    acc[meal.mealDate].push(meal)
    return acc
  }, {})
  const dates = Object.keys(byDate).sort()
  const current = activeDate && byDate[activeDate] ? activeDate : dates[0]
  const idx = dates.indexOf(current)

  const isChanged = (meal) =>
    meal.items.map((i) => i.id).sort().join(',') !== (selections[meal.mealId] || []).slice().sort().join(',')
  const unsavedDates = new Set(dates.filter((d) => byDate[d].some(isChanged)))

  return (
    <div>
      <div className="spread" style={{ alignItems: 'flex-end', flexWrap: 'wrap', gap: 12 }}>
        <div>
          <h1>Menu — next 14 days</h1>
          <p className="page-subtitle">Choose which dishes are served at each meal, and preview the impact before saving.</p>
        </div>
        {unsavedDates.size > 0 && (
          <span className="badge badge-tone-amber" style={{ marginBottom: 18 }}>
            Unsaved changes on {unsavedDates.size} day{unsavedDates.size > 1 ? 's' : ''}
          </span>
        )}
      </div>
      {error && <ErrorBox message={error} />}
      {dates.length === 0 && <EmptyState>No upcoming meals found.</EmptyState>}

      {dates.length > 0 && (
        <div className="row" style={{ gap: 8, alignItems: 'center' }}>
          <button className="icon-button" aria-label="Previous day" disabled={idx <= 0} onClick={() => setActiveDate(dates[idx - 1])}>
            <ChevronLeft size={18} />
          </button>
          <div className="date-strip grow" role="tablist" aria-label="Menu dates" style={{ flex: 1, minWidth: 0 }}>
            {dates.map((d) => {
              const dt = new Date(`${d}T00:00:00`)
              return (
                <button
                  key={d}
                  role="tab"
                  aria-selected={d === current}
                  className={`date-chip ${d === current ? 'active' : ''}`}
                  onClick={() => setActiveDate(d)}
                  title={unsavedDates.has(d) ? 'Has unsaved changes' : undefined}
                >
                  {unsavedDates.has(d) && <span className="dc-dot" />}
                  <span className="dc-dow">{dt.toLocaleDateString('en-IN', { weekday: 'short' })}</span>
                  <span className="dc-day">{dt.getDate()}</span>
                  <span className="dc-mon">{dt.toLocaleDateString('en-IN', { month: 'short' })}</span>
                </button>
              )
            })}
          </div>
          <button className="icon-button" aria-label="Next day" disabled={idx >= dates.length - 1} onClick={() => setActiveDate(dates[idx + 1])}>
            <ChevronRight size={18} />
          </button>
        </div>
      )}

      {current && (
        <div className="panel" key={current}>
          <h2>{formatDate(current)}</h2>
          <div className="menu-day-grid">
          {byDate[current].map((meal) => {
            const changed = isChanged(meal)
            return (
              <div className="meal-card" key={meal.mealId}>
                <div className="meal-card-header">
                  <span className="meal-card-title"><MealIcon type={meal.mealType} size={18} />{titleCase(meal.mealType)}</span>
                  <span className="row small muted">
                    {(selections[meal.mealId] || []).length} dishes
                    {changed && <span className="badge badge-tone-amber">Unsaved</span>}
                    {savedId === meal.mealId && !changed && <span className="badge badge-tone-green">Saved</span>}
                  </span>
                </div>
                <div style={{ marginBottom: 6 }}>
                  {foodItems.map((item) => {
                    const on = (selections[meal.mealId] || []).includes(item.id)
                    return (
                      <label key={item.id} className={`dish-chip ${on ? 'selected' : ''}`} title={item.popularity != null ? `Popularity ${Math.round(item.popularity * 100)}%` : undefined}>
                        <input type="checkbox" checked={on} onChange={() => toggleItem(meal.mealId, item.id)} />
                        {on && <Check size={13} />}
                        {item.name}
                      </label>
                    )
                  })}
                </div>
                <div className="form-actions">
                  <button className="primary" disabled={savingId === meal.mealId} onClick={() => save(meal.mealId)}>
                    <Save size={15} /> {savingId === meal.mealId ? 'Saving…' : 'Save'}
                  </button>
                  <button disabled={!changed || previewingId === meal.mealId} onClick={() => previewImpact(meal.mealId)}>
                    <Wand2 size={15} /> {previewingId === meal.mealId ? 'Previewing…' : 'Preview impact'}
                  </button>
                  {changed && (
                    <button className="ghost" onClick={() => {
                      setSelections((prev) => ({ ...prev, [meal.mealId]: meal.items.map((i) => i.id) }))
                      setPreviews((prev) => ({ ...prev, [meal.mealId]: null }))
                    }}>
                      <RotateCcw size={15} /> Reset
                    </button>
                  )}
                </div>
                <ImpactPreview preview={previews[meal.mealId]} />
              </div>
            )
          })}
          </div>
        </div>
      )}
    </div>
  )
}
