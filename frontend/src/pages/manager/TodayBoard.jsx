import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, Circle, Clock, AlertTriangle, ArrowRight, Sparkles, PartyPopper, RefreshCw } from 'lucide-react'
import client, { apiErrorMessage } from '../../api/client.js'
import { titleCase } from '../../utils/format.js'
import { servingDate, servingTimeLabel, localIsoDate } from '../../utils/mealCutoff.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import RiskBadge from '../../components/RiskBadge.jsx'
import MealIcon from '../../components/MealIcon.jsx'
import ProgressRing from '../../components/ProgressRing.jsx'
import { useToast } from '../../context/ToastContext.jsx'
import { useAuth } from '../../context/AuthContext.jsx'
import useNow, { greeting, splitDuration } from '../../lib/useNow.js'

const STEPS = [
  { key: 'hasPrediction', label: 'Prediction' },
  { key: 'hasPreparation', label: 'Preparation logged' },
  { key: 'hasService', label: 'Service logged' },
  { key: 'hasWaste', label: 'Waste logged' }
]

const ORDER = { BREAKFAST: 0, LUNCH: 1, DINNER: 2 }
const SERVICE_WINDOW_MS = 90 * 60 * 1000

function stepsDone(meal) {
  return STEPS.filter((s) => meal[s.key]).length
}

function ActionButton({ meal, requesting, onRequest, primary = true }) {
  if (meal.nextAction === 'Request prediction') {
    return (
      <button className={primary ? 'primary' : ''} disabled={requesting === meal.mealId} onClick={() => onRequest(meal.mealId)}>
        <Sparkles size={15} />
        {requesting === meal.mealId ? 'Requesting…' : 'Request prediction'}
      </button>
    )
  }
  if (['Log preparation', 'Log service', 'Log waste'].includes(meal.nextAction)) {
    return (
      <Link to="/manager/daily-entry"><button className={primary ? 'primary' : ''}>{meal.nextAction} <ArrowRight size={15} /></button></Link>
    )
  }
  if (meal.nextAction === 'Report surplus') {
    return <Link to="/manager/donations"><button>Report surplus <ArrowRight size={15} /></button></Link>
  }
  return null
}

export default function TodayBoard() {
  const { user } = useAuth()
  const [meals, setMeals] = useState(null)
  const [error, setError] = useState('')
  const [requesting, setRequesting] = useState(null)
  const [refreshing, setRefreshing] = useState(false)
  const toast = useToast()
  const now = useNow(1000)

  async function load() {
    setError('')
    try {
      const res = await client.get('/manager/today')
      setMeals(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
  }, [])

  async function refresh() {
    setRefreshing(true)
    await load()
    setRefreshing(false)
  }

  async function quickRequestPrediction(mealId) {
    setRequesting(mealId)
    try {
      await client.post('/manager/predictions/request', { mealId })
      toast.success('Prediction requested.')
      await load()
    } catch (err) {
      toast.error(apiErrorMessage(err))
    } finally {
      setRequesting(null)
    }
  }

  const today = localIsoDate(now)
  const sorted = useMemo(() => [...(meals || [])].sort((a, b) => (ORDER[a.mealType] ?? 9) - (ORDER[b.mealType] ?? 9)), [meals])

  // The "next" meal is the first one still being served or yet to be served.
  const nextMeal = sorted.find((m) => servingDate(today, m.mealType).getTime() + SERVICE_WINDOW_MS > now.getTime())
  const totalSteps = sorted.length * STEPS.length
  const doneSteps = sorted.reduce((sum, m) => sum + stepsDone(m), 0)
  const overdueCount = sorted.filter((m) => m.overdue).length

  if (error && meals === null) return <ErrorBox message={error} />
  if (meals === null) return <LoadingState label="Loading today's meals…" />

  const firstName = user?.name?.split(' ')[0] || ''
  let countdown = null
  let serving = false
  if (nextMeal) {
    const diff = servingDate(today, nextMeal.mealType).getTime() - now.getTime()
    serving = diff <= 0
    countdown = splitDuration(diff)
  }

  return (
    <div>
      <section className="hero">
        <div className="hero-grid">
          <div>
            <div className="hero-eyebrow">
              <span className="live-dot" /> Live · {now.toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'long' })}
            </div>
            <h1 style={{ fontSize: 32, marginBottom: 8 }}>{greeting(now)}, {firstName}</h1>
            <p className="hero-sub">
              {sorted.length === 0
                ? 'No meals are scheduled for today.'
                : `${doneSteps} of ${totalSteps} workflow steps done across today's ${sorted.length} meals${overdueCount ? ` — ${overdueCount} overdue` : ''}.`}
            </p>

            {nextMeal ? (
              <>
                <div className="hero-eyebrow" style={{ marginTop: 22, marginBottom: 0 }}>
                  <Clock size={13} /> {serving ? 'Being served now' : 'Next service'} · {titleCase(nextMeal.mealType)} at {servingTimeLabel(nextMeal.mealType)}
                </div>
                {!serving && (
                  <div className="countdown" aria-label="Time until next service">
                    <div className="countdown-unit"><strong>{String(countdown.hours + countdown.days * 24).padStart(2, '0')}</strong><span>hrs</span></div>
                    <div className="countdown-unit"><strong>{String(countdown.minutes).padStart(2, '0')}</strong><span>min</span></div>
                    <div className="countdown-unit"><strong>{String(countdown.seconds).padStart(2, '0')}</strong><span>sec</span></div>
                  </div>
                )}
                {serving && <div style={{ height: 18 }} />}
                <div className="form-actions" style={{ marginTop: 0 }}>
                  <ActionButton meal={nextMeal} requesting={requesting} onRequest={quickRequestPrediction} />
                  <button onClick={refresh} disabled={refreshing}><RefreshCw size={15} className={refreshing ? 'spin' : ''} /> Refresh</button>
                </div>
              </>
            ) : sorted.length > 0 ? (
              <div className="form-actions" style={{ marginTop: 22 }}>
                <span className="hero-eyebrow" style={{ margin: 0 }}><PartyPopper size={14} /> Service is over for today</span>
                {sorted.some((m) => stepsDone(m) < STEPS.length) && (
                  <Link to="/manager/daily-entry"><button className="primary">Finish logging <ArrowRight size={15} /></button></Link>
                )}
              </div>
            ) : null}
          </div>
          {sorted.length > 0 && (
            <ProgressRing value={doneSteps} total={totalSteps} label="of today's workflow" />
          )}
        </div>
      </section>

      {error && <ErrorBox message={error} />}
      {meals.length === 0 && <EmptyState>No meals scheduled for today. Add menus from the Menu page.</EmptyState>}

      <div className="day-timeline">
        {sorted.map((meal) => {
          const done = stepsDone(meal)
          const isNext = nextMeal?.mealId === meal.mealId
          return (
            <div className={`timeline-card ${isNext ? 'is-next' : ''}`} key={meal.mealId}>
              <div className="spread" style={{ alignItems: 'flex-start' }}>
                <div className="row">
                  <MealIcon type={meal.mealType} />
                  <div>
                    <div className="meal-card-title">{titleCase(meal.mealType)}</div>
                    <div className="small muted">Served at {servingTimeLabel(meal.mealType)}</div>
                  </div>
                </div>
                {meal.latestPrediction ? <RiskBadge risk={meal.latestPrediction.risk} /> : <span className="badge badge-unknown">No forecast</span>}
              </div>

              <div className="meal-progress"><div style={{ width: `${(done / STEPS.length) * 100}%` }} /></div>
              <div className="spread small muted" style={{ marginBottom: 12 }}>
                <span>{done}/{STEPS.length} steps</span>
                {meal.overdue && <span className="overdue-tag"><AlertTriangle size={12} /> Overdue</span>}
                {isNext && !meal.overdue && <span className="badge badge-tone-accent">Up next</span>}
              </div>

              <div style={{ display: 'grid', gap: 8, marginBottom: 14 }}>
                {STEPS.map((step) => {
                  const ok = meal[step.key]
                  return (
                    <div key={step.key} className="row small" style={{ color: ok ? 'var(--text)' : 'var(--text-muted)', fontWeight: ok ? 600 : 500 }}>
                      {ok ? <CheckCircle2 size={16} color="var(--green)" /> : <Circle size={16} />}
                      {step.label}
                    </div>
                  )
                })}
              </div>

              <ActionButton meal={meal} requesting={requesting} onRequest={quickRequestPrediction} primary={isNext || meal.overdue} />
            </div>
          )
        })}
      </div>
    </div>
  )
}
