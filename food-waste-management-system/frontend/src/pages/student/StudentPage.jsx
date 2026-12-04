import { useEffect, useMemo, useRef, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import {
  Check, X, Lock, Sun, CloudRain, Thermometer, Snowflake, Clock, Star, Flag, CalendarCheck2,
  CalendarX2, Trophy, Flame, Leaf, Moon, Utensils, CheckCheck
} from 'lucide-react'
import client, { apiErrorMessage } from '../../api/client.js'
import { formatDate, formatKg, titleCase } from '../../utils/format.js'
import { cutoffDate, servingTimeLabel, localIsoDate } from '../../utils/mealCutoff.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import { Drawer, Tabs } from '../../components/ui.jsx'
import StarRating from '../../components/StarRating.jsx'
import ImpactPanel from '../../components/ImpactPanel.jsx'
import MealIcon from '../../components/MealIcon.jsx'
import DataTable from '../../components/DataTable.jsx'
import { useToast } from '../../context/ToastContext.jsx'
import { useAuth } from '../../context/AuthContext.jsx'
import useNow, { greeting, splitDuration } from '../../lib/useNow.js'
import { AnimatedNumber, pulse } from '../../lib/motion.jsx'

const MEAL_TYPES = ['BREAKFAST', 'LUNCH', 'DINNER']
const WEATHER_ICON = { SUNNY: Sun, RAINY: CloudRain, HOT: Thermometer, COLD: Snowflake }
// Same per-meal portion estimate the donations page uses.
const KG_PER_MEAL = 0.4

function ordinal(n) {
  const s = ['th', 'st', 'nd', 'rd']
  const v = n % 100
  return n + (s[(v - 20) % 10] || s[v] || s[0])
}

function shortCutoff(meal, now) {
  const diff = cutoffDate(meal.mealDate, meal.mealType).getTime() - now.getTime()
  if (diff <= 0) return null
  const hours = diff / 3600000
  if (hours < 1) return { text: `${Math.max(1, Math.round(hours * 60))}m left`, urgent: true }
  if (hours < 24) return { text: `${Math.floor(hours)}h ${Math.round((hours % 1) * 60)}m left`, urgent: hours < 6 }
  return { text: `Open till ${cutoffDate(meal.mealDate, meal.mealType).toLocaleDateString('en-IN', { weekday: 'short' })}`, urgent: false }
}

function FeedbackForm({ meal, onSubmitted }) {
  const [mode, setMode] = useState(null) // 'RATING' | 'ISSUE' | null
  const [rating, setRating] = useState(5)
  const [comment, setComment] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  async function submit(type) {
    setError('')
    if (type === 'ISSUE' && !comment.trim()) {
      setError('Describe what went wrong.')
      return
    }
    setSubmitting(true)
    try {
      await client.post(`/student/meals/${meal.mealId}/feedback`, {
        type,
        rating: type === 'RATING' ? rating : null,
        comment: type === 'ISSUE' ? comment : null
      })
      setMode(null)
      setComment('')
      onSubmitted(type)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setSubmitting(false)
    }
  }

  if (mode === null) {
    return (
      <div className="form-actions" style={{ marginTop: 0 }}>
        <button onClick={() => setMode('RATING')}><Star size={15} /> Rate this meal</button>
        <button onClick={() => setMode('ISSUE')}><Flag size={15} /> Report an issue</button>
      </div>
    )
  }

  if (mode === 'RATING') {
    return (
      <div>
        <label>How was it?</label>
        <StarRating value={rating} onChange={setRating} />
        {error && <ErrorBox message={error} />}
        <div className="form-actions">
          <button className="primary" disabled={submitting} onClick={() => submit('RATING')}>
            {submitting ? 'Submitting…' : 'Submit rating'}
          </button>
          <button className="ghost" onClick={() => setMode(null)}>Cancel</button>
        </div>
      </div>
    )
  }

  return (
    <div>
      <label htmlFor="issue-text">What went wrong?</label>
      <textarea id="issue-text" value={comment} onChange={(e) => setComment(e.target.value)} rows={3} style={{ width: '100%' }} placeholder="e.g. Rice was undercooked" />
      {error && <ErrorBox message={error} />}
      <div className="form-actions">
        <button className="primary" disabled={submitting} onClick={() => submit('ISSUE')}>
          {submitting ? 'Submitting…' : 'Submit issue'}
        </button>
        <button className="ghost" onClick={() => setMode(null)}>Cancel</button>
      </div>
    </div>
  )
}

function RsvpButton({ meal, saving, onToggle }) {
  const ref = useRef(null)
  const disabled = meal.attendanceLocked || saving
  return (
    <button
      ref={ref}
      className={`rsvp ${meal.willAttend ? 'on' : ''}`}
      disabled={disabled}
      aria-pressed={meal.willAttend}
      aria-label={`${titleCase(meal.mealType)} on ${formatDate(meal.mealDate)}: ${meal.willAttend ? 'attending' : 'not attending'}${meal.attendanceLocked ? ' (booking closed)' : ', click to change'}`}
      onClick={(e) => {
        e.stopPropagation()
        pulse(ref.current)
        onToggle(meal)
      }}
    >
      {meal.attendanceLocked ? <Lock size={13} /> : meal.willAttend ? <Check size={14} /> : <X size={14} />}
      {meal.willAttend ? "I'm in" : 'Skipping'}
    </button>
  )
}

function PlannerCell({ meal, now, saving, onToggle, onOpen }) {
  if (!meal) return <div className="planner-cell empty">No meal</div>
  const WeatherIcon = WEATHER_ICON[meal.weather] || Sun
  const cutoff = !meal.attendanceLocked ? shortCutoff(meal, now) : null
  const cls = `planner-cell ${meal.willAttend ? 'attending' : 'skipping'} ${meal.attendanceLocked ? 'locked' : ''}`
  return (
    <div className={cls} role="button" tabIndex={0} onClick={() => onOpen(meal)} onKeyDown={(e) => e.key === 'Enter' && onOpen(meal)}>
      <div className="planner-body">
        <div className="planner-dishes">
          {meal.items.length === 0 ? <em>Menu not published yet</em> : meal.items.map((i) => i.name).join(' · ')}
        </div>
        <div className={`planner-meta ${cutoff?.urgent ? 'warn' : ''}`} style={{ marginTop: 6 }}>
          <span title={titleCase(meal.weather)} style={{ display: 'inline-flex' }}><WeatherIcon size={12} /></span>
          {meal.eventType !== 'NONE' && <span className="badge badge-tone-violet" style={{ padding: '0 6px', fontSize: 10 }}>{titleCase(meal.eventType)}</span>}
          {meal.attendanceLocked ? <><Lock size={11} /> Closed</> : cutoff ? <><Clock size={11} /> {cutoff.text}</> : null}
        </div>
      </div>
      <RsvpButton meal={meal} saving={saving} onToggle={onToggle} />
    </div>
  )
}

function WeekPlanner({ meals, savingIds, onToggle, onOpen, now }) {
  const dates = useMemo(() => [...new Set(meals.map((m) => m.mealDate))].sort(), [meals])
  const byKey = useMemo(() => {
    const map = {}
    meals.forEach((m) => { map[`${m.mealDate}-${m.mealType}`] = m })
    return map
  }, [meals])
  const today = localIsoDate(now)

  if (dates.length === 0) return <EmptyState icon={Utensils}>No meals scheduled this week yet.</EmptyState>

  return (
    <>
      <div className="planner-scroll">
        <div className="planner" style={{ '--days': dates.length }}>
          <div />
          {dates.map((d) => {
            const date = new Date(`${d}T00:00:00`)
            return (
              <div key={d} className={`planner-day-head ${d === today ? 'today' : ''}`}>
                <div className="dow">{d === today ? 'Today' : date.toLocaleDateString('en-IN', { weekday: 'short' })}</div>
                <div className="dom">{date.getDate()}</div>
                <div className="dow" style={{ letterSpacing: 0, textTransform: 'none' }}>{date.toLocaleDateString('en-IN', { month: 'short' })}</div>
              </div>
            )
          })}
          {MEAL_TYPES.map((type) => (
            <PlannerRow key={type} type={type} dates={dates} byKey={byKey} savingIds={savingIds} onToggle={onToggle} onOpen={onOpen} now={now} />
          ))}
        </div>
      </div>

      <div className="planner-mobile">
        {dates.map((d) => (
          <div className="planner-mobile-day" key={d}>
            <h3>
              {d === today && <span className="badge badge-tone-accent">Today</span>}
              {new Date(`${d}T00:00:00`).toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'short' })}
            </h3>
            <div className="planner-mobile-row">
              {MEAL_TYPES.map((type) => {
                const meal = byKey[`${d}-${type}`]
                if (!meal) return null
                return (
                  <div key={type} className="row" style={{ alignItems: 'stretch' }}>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <div className="small muted" style={{ fontWeight: 700, marginBottom: 4 }}>{titleCase(type)} · {servingTimeLabel(type)}</div>
                      <PlannerCell meal={meal} now={now} saving={savingIds.has(meal.mealId)} onToggle={onToggle} onOpen={onOpen} />
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        ))}
      </div>
    </>
  )
}

function PlannerRow({ type, dates, byKey, savingIds, onToggle, onOpen, now }) {
  return (
    <>
      <div className="planner-meal-label">
        <MealIcon type={type} size={18} />
        <span>{titleCase(type)}</span>
        <span style={{ fontWeight: 500, fontSize: 11, color: 'var(--text-muted)' }}>{servingTimeLabel(type)}</span>
      </div>
      {dates.map((d) => {
        const meal = byKey[`${d}-${type}`]
        return (
          <PlannerCell
            key={`${d}-${type}`}
            meal={meal}
            now={now}
            saving={meal ? savingIds.has(meal.mealId) : false}
            onToggle={onToggle}
            onOpen={onOpen}
          />
        )
      })}
    </>
  )
}

// Consecutive days (most recent first) on which at least one meal was booked.
function computeStreak(history) {
  const days = {}
  history.forEach((h) => {
    days[h.mealDate] = (days[h.mealDate] || 0) + (h.booked ? 1 : 0)
  })
  const sorted = Object.keys(days).sort().reverse()
  let streak = 0
  for (const d of sorted) {
    if (days[d] > 0) streak += 1
    else break
  }
  return streak
}

function HistoryView() {
  const [history, setHistory] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    client.get('/student/history').then((res) => setHistory(res.data)).catch((err) => setError(apiErrorMessage(err)))
  }, [])

  const stats = useMemo(() => {
    if (!history) return null
    const booked = history.filter((h) => h.booked).length
    const skipped = history.length - booked
    const perDay = {}
    history.forEach((h) => {
      perDay[h.mealDate] = (perDay[h.mealDate] || 0) + (h.booked ? 1 : 0)
    })
    const strip = Object.keys(perDay).sort().slice(-42).map((d) => ({ date: d, count: perDay[d] }))
    return {
      booked,
      skipped,
      rate: history.length ? Math.round((booked / history.length) * 100) : 0,
      streak: computeStreak(history),
      strip
    }
  }, [history])

  if (error) return <ErrorBox message={error} />
  if (history === null) return <LoadingState label="Loading history…" />

  const columns = [
    { key: 'mealDate', label: 'Date', render: (r) => formatDate(r.mealDate), sortValue: (r) => r.mealDate },
    { key: 'mealType', label: 'Meal', render: (r) => <span className="row"><MealIcon type={r.mealType} size={14} />{titleCase(r.mealType)}</span> },
    { key: 'booked', label: 'Booked', render: (r) => (r.booked ? <span className="badge badge-tone-green">Booked</span> : <span className="badge badge-tone-neutral">Skipped</span>), sortValue: (r) => (r.booked ? 1 : 0) }
  ]

  return (
    <div>
      <div className="student-stats">
        <div className="kpi tone-amber">
          <div className="kpi-head"><div className="kpi-label">Booking streak</div><div className="kpi-icon"><Flame size={17} /></div></div>
          <div className="kpi-value"><span className="streak-flame">🔥</span> <AnimatedNumber value={stats.streak} format={(v) => `${Math.round(v)} day${Math.round(v) === 1 ? '' : 's'}`} /></div>
          <div className="kpi-delta neutral">Days in a row with a meal booked</div>
        </div>
        <div className="kpi tone-accent">
          <div className="kpi-head"><div className="kpi-label">Meals booked</div><div className="kpi-icon"><CalendarCheck2 size={17} /></div></div>
          <div className="kpi-value"><AnimatedNumber value={stats.booked} format={(v) => Math.round(v).toLocaleString('en-IN')} /></div>
          <div className="kpi-delta neutral">{stats.rate}% of meals in your history</div>
        </div>
        <div className="kpi tone-sky">
          <div className="kpi-head"><div className="kpi-label">Meals skipped</div><div className="kpi-icon"><CalendarX2 size={17} /></div></div>
          <div className="kpi-value"><AnimatedNumber value={stats.skipped} format={(v) => Math.round(v).toLocaleString('en-IN')} /></div>
          <div className="kpi-delta neutral">Not booked in advance</div>
        </div>
        <div className="kpi tone-green">
          <div className="kpi-head"><div className="kpi-label">Food not cooked for you</div><div className="kpi-icon"><Leaf size={17} /></div></div>
          <div className="kpi-value">≈ <AnimatedNumber value={stats.skipped * KG_PER_MEAL} format={formatKg} /></div>
          <div className="kpi-delta neutral">Estimate at {KG_PER_MEAL} kg per skipped meal</div>
        </div>
      </div>

      {stats.strip.length > 0 && (
        <div className="panel">
          <div className="panel-header">
            <h2>Last {stats.strip.length} days</h2>
            <div className="planner-legend">
              <span><i style={{ background: 'var(--border)' }} />0</span>
              <span><i className="history-dot l1" style={{ width: 10, height: 10 }} />1</span>
              <span><i className="history-dot l2" style={{ width: 10, height: 10 }} />2</span>
              <span><i className="history-dot l3" style={{ width: 10, height: 10 }} />3 meals booked</span>
            </div>
          </div>
          <div className="history-strip">
            {stats.strip.map((d) => (
              <div key={d.date} className={`history-dot ${d.count ? `l${Math.min(3, d.count)}` : ''}`} title={`${formatDate(d.date)}: ${d.count} meal(s) booked`} />
            ))}
          </div>
        </div>
      )}

      <div className="panel">
        <h2>My bookings</h2>
        {history.length === 0 ? (
          <EmptyState>No booking history yet.</EmptyState>
        ) : (
          <DataTable columns={columns} rows={history.map((h) => ({ ...h, id: h.mealId }))} exportFilename="my-meal-history" pageSize={14} />
        )}
      </div>
    </div>
  )
}

export default function StudentPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const tab = location.pathname.endsWith('/history') ? 'history' : 'week'
  const { user } = useAuth()
  const [meals, setMeals] = useState(null)
  const [summary, setSummary] = useState(null)
  const [error, setError] = useState('')
  const [savingIds, setSavingIds] = useState(() => new Set())
  const [openMealId, setOpenMealId] = useState(null)
  const [bulkBusy, setBulkBusy] = useState(false)
  const toast = useToast()
  const now = useNow(30000)

  async function load() {
    setError('')
    try {
      const [menuRes, summaryRes] = await Promise.all([
        client.get('/student/menu'),
        client.get('/student/mess-summary')
      ])
      setMeals(menuRes.data)
      setSummary(summaryRes.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
  }, [])

  function setSaving(id, on) {
    setSavingIds((prev) => {
      const next = new Set(prev)
      if (on) next.add(id)
      else next.delete(id)
      return next
    })
  }

  // Optimistic: flip immediately, roll back if the server refuses (e.g. cutoff passed).
  async function toggleAttendance(meal) {
    const target = !meal.willAttend
    setSaving(meal.mealId, true)
    setMeals((prev) => prev.map((m) => (m.mealId === meal.mealId ? { ...m, willAttend: target } : m)))
    try {
      await client.put(`/student/meals/${meal.mealId}/attendance`, { willAttend: target })
    } catch (err) {
      setMeals((prev) => prev.map((m) => (m.mealId === meal.mealId ? { ...m, willAttend: !target } : m)))
      toast.error(apiErrorMessage(err))
    } finally {
      setSaving(meal.mealId, false)
    }
  }

  async function bulkSet(filterFn, willAttend, doneLabel) {
    const targets = (meals || []).filter((m) => !m.attendanceLocked && m.willAttend !== willAttend && filterFn(m))
    if (targets.length === 0) {
      toast.info('Nothing to change — those meals are already set.')
      return
    }
    setBulkBusy(true)
    const results = await Promise.allSettled(
      targets.map((m) => client.put(`/student/meals/${m.mealId}/attendance`, { willAttend }))
    )
    const ok = results.filter((r) => r.status === 'fulfilled').length
    const failed = targets.length - ok
    if (failed === 0) toast.success(`${doneLabel} ${ok} meal${ok === 1 ? '' : 's'}.`)
    else toast.error(`${doneLabel} ${ok} of ${targets.length} — ${failed} could not be changed.`)
    await load()
    setBulkBusy(false)
  }

  const isWeekend = (m) => {
    const day = new Date(`${m.mealDate}T00:00:00`).getDay()
    return day === 0 || day === 6
  }

  const openMeal = meals?.find((m) => m.mealId === openMealId) || null

  const weekStats = useMemo(() => {
    if (!meals) return null
    const attending = meals.filter((m) => m.willAttend).length
    const open = meals.filter((m) => !m.attendanceLocked)
    const nextOpen = [...open].sort((a, b) => cutoffDate(a.mealDate, a.mealType) - cutoffDate(b.mealDate, b.mealType))[0]
    return { attending, total: meals.length, skipping: meals.length - attending, openCount: open.length, nextOpen }
  }, [meals])

  if (error && meals === null) return <ErrorBox message={error} />
  if (meals === null) return <LoadingState label="Loading this week's menu…" />

  const firstName = user?.name?.split(' ')[0] || ''
  const next = weekStats.nextOpen
  const nextCountdown = next ? splitDuration(cutoffDate(next.mealDate, next.mealType).getTime() - now.getTime()) : null

  return (
    <div>
      <section className="hero">
        <div className="hero-grid">
          <div>
            <div className="hero-eyebrow"><span className="live-dot" /> {summary?.messName || user?.messName || 'Your mess'}</div>
            <h1 style={{ fontSize: 32, marginBottom: 8 }}>{greeting(now)}, {firstName}</h1>
            <p className="hero-sub">
              Tell the mess which meals you'll eat — they cook to your bookings, so every “skip” is food that never gets wasted.
            </p>
            <div className="hero-stats">
              <div className="hero-stat">
                <div className="hero-stat-label">Booked this week</div>
                <div className="hero-stat-value"><AnimatedNumber value={weekStats.attending} format={(v) => Math.round(v)} />/{weekStats.total}</div>
              </div>
              <div className="hero-stat">
                <div className="hero-stat-label">Still open to change</div>
                <div className="hero-stat-value"><AnimatedNumber value={weekStats.openCount} format={(v) => Math.round(v)} /></div>
              </div>
              {summary?.leaderboardRank && (
                <div className="hero-stat">
                  <div className="hero-stat-label">Mess rank this month</div>
                  <div className="hero-stat-value"><Trophy size={18} style={{ verticalAlign: -2, color: '#FDE68A' }} /> {ordinal(summary.leaderboardRank)}<span style={{ fontSize: 14, opacity: 0.7 }}> / {summary.totalMesses}</span></div>
                </div>
              )}
            </div>
          </div>

          {next && (
            <div className="hero-stat" style={{ padding: 20 }}>
              <div className="hero-eyebrow" style={{ marginBottom: 6 }}><Clock size={13} /> Next booking cutoff</div>
              <div style={{ fontFamily: 'var(--font-display)', fontWeight: 800, fontSize: 20 }}>
                {titleCase(next.mealType)} · {new Date(`${next.mealDate}T00:00:00`).toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' })}
              </div>
              <div className="small" style={{ opacity: 0.75, marginTop: 2 }}>
                {next.items.length ? next.items.map((i) => i.name).join(', ') : 'Menu not published yet'}
              </div>
              <div className="countdown" style={{ margin: '14px 0' }}>
                {nextCountdown.days > 0 && <div className="countdown-unit"><strong>{nextCountdown.days}</strong><span>days</span></div>}
                <div className="countdown-unit"><strong>{String(nextCountdown.hours).padStart(2, '0')}</strong><span>hrs</span></div>
                <div className="countdown-unit"><strong>{String(nextCountdown.minutes).padStart(2, '0')}</strong><span>min</span></div>
              </div>
              <button className={next.willAttend ? '' : 'primary'} disabled={savingIds.has(next.mealId)} onClick={() => toggleAttendance(next)} style={{ width: '100%' }}>
                {next.willAttend ? <><X size={15} /> Can't make it — skip</> : <><Check size={15} /> Count me in</>}
              </button>
            </div>
          )}
        </div>
      </section>

      {error && <ErrorBox message={error} />}

      <Tabs
        tabs={[{ key: 'week', label: 'This week' }, { key: 'history', label: 'My history' }]}
        active={tab}
        onChange={(key) => navigate(key === 'history' ? '/student/history' : '/student')}
      />

      {tab === 'week' ? (
        <div>
          <div className="planner-toolbar">
            <div className="form-actions" style={{ marginTop: 0 }}>
              <button disabled={bulkBusy} onClick={() => bulkSet(() => true, true, 'Booked')}><CheckCheck size={15} /> Book everything open</button>
              <button disabled={bulkBusy} onClick={() => bulkSet((m) => m.mealType === 'DINNER', true, 'Booked')}><Moon size={15} /> Book all dinners</button>
              <button disabled={bulkBusy} onClick={() => bulkSet(isWeekend, false, 'Skipped')}><CalendarX2 size={15} /> Skip weekend</button>
            </div>
            <div className="planner-legend">
              <span><i style={{ background: 'var(--accent)' }} />Attending</span>
              <span><i style={{ background: 'var(--border-strong)' }} />Skipping</span>
              <span><Lock size={11} style={{ verticalAlign: -1, marginRight: 4 }} />Closed 4 h before serving</span>
            </div>
          </div>
          <WeekPlanner meals={meals} savingIds={savingIds} onToggle={toggleAttendance} onOpen={(m) => setOpenMealId(m.mealId)} now={now} />

          <div style={{ marginTop: 24 }}>
            {summary && <ImpactPanel impact={summary.impact} compact />}
          </div>
        </div>
      ) : (
        <HistoryView />
      )}

      <Drawer
        open={!!openMeal}
        title={openMeal ? `${titleCase(openMeal.mealType)} · ${new Date(`${openMeal.mealDate}T00:00:00`).toLocaleDateString('en-IN', { weekday: 'long', day: 'numeric', month: 'short' })}` : ''}
        onClose={() => setOpenMealId(null)}
      >
        {openMeal && (
          <div>
            <div className="row" style={{ marginBottom: 16 }}>
              <MealIcon type={openMeal.mealType} />
              <div>
                <div style={{ fontWeight: 700 }}>Served at {servingTimeLabel(openMeal.mealType)}</div>
                <div className="small muted">
                  {titleCase(openMeal.weather)}{openMeal.eventType !== 'NONE' ? ` · ${titleCase(openMeal.eventType)}` : ''}
                </div>
              </div>
            </div>

            <h3>On the menu</h3>
            <div style={{ marginBottom: 18 }}>
              {openMeal.items.length === 0
                ? <span className="muted">Menu not published yet.</span>
                : openMeal.items.map((i) => <span key={i.id ?? i.name} className="tag">{i.name}</span>)}
            </div>

            <h3>Your booking</h3>
            <div className="panel" style={{ padding: 14, marginBottom: 18 }}>
              <div className="spread">
                <span style={{ fontWeight: 650 }}>{openMeal.willAttend ? "You're attending" : "You're skipping this meal"}</span>
                <div style={{ width: 140 }}>
                  <RsvpButton meal={openMeal} saving={savingIds.has(openMeal.mealId)} onToggle={toggleAttendance} />
                </div>
              </div>
              <div className="small muted" style={{ marginTop: 8 }}>
                {openMeal.attendanceLocked
                  ? openMeal.lockReason || 'Booking for this meal is closed.'
                  : `You can change this until ${cutoffDate(openMeal.mealDate, openMeal.mealType).toLocaleString('en-IN', { weekday: 'short', hour: 'numeric', minute: '2-digit' })}.`}
              </div>
            </div>

            <h3>Feedback</h3>
            <FeedbackForm
              meal={openMeal}
              onSubmitted={(type) => toast.success(type === 'RATING' ? 'Thanks — rating submitted.' : 'Issue reported to the mess manager.')}
            />
          </div>
        )}
      </Drawer>
    </div>
  )
}
