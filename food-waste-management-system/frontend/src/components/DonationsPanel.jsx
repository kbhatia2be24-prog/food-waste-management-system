import { useMemo, useState } from 'react'
import { formatDateTime, formatKg, formatNumber } from '../utils/format.js'
import { EmptyState } from './StateViews.jsx'
import DonationStepper from './DonationStepper.jsx'

const NEXT_STATUS = {
  REPORTED: ['NGO_NOTIFIED', 'CANCELLED'],
  NGO_NOTIFIED: ['ACCEPTED', 'CANCELLED'],
  ACCEPTED: ['PICKED_UP', 'CANCELLED'],
  PICKED_UP: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: []
}

const KG_PER_MEAL = 0.4

function shortDateTime(value) {
  if (!value) return '—'
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  return `${d.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' })}, ${d.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}`
}

function pickupCountdown(pickupTime) {
  if (!pickupTime) return null
  const diffMs = new Date(pickupTime).getTime() - Date.now()
  const hours = diffMs / (1000 * 60 * 60)
  if (Number.isNaN(hours)) return null
  if (hours < 0) return { text: 'Overdue', overdue: true }
  if (hours < 1) return { text: `${Math.round(hours * 60)} min`, overdue: false }
  return { text: `${hours.toFixed(1)} h`, overdue: false }
}

function NgoPerformanceTable({ donations }) {
  const rows = useMemo(() => {
    const byNgo = {}
    for (const d of donations) {
      if (!d.ngoName) continue
      const entry = byNgo[d.ngoName] || { ngo: d.ngoName, accepted: 0, totalKg: 0, pickupHours: [] }
      if (['ACCEPTED', 'PICKED_UP', 'COMPLETED'].includes(d.status)) {
        entry.accepted += 1
        entry.totalKg += d.quantityKg
      }
      if (d.pickupTime && d.createdAt) {
        const hours = (new Date(d.pickupTime) - new Date(d.createdAt)) / (1000 * 60 * 60)
        if (hours > 0) entry.pickupHours.push(hours)
      }
      byNgo[d.ngoName] = entry
    }
    return Object.values(byNgo)
  }, [donations])

  if (rows.length === 0) return <EmptyState>No NGO activity yet.</EmptyState>

  return (
    <table>
      <thead>
        <tr>
          <th>NGO</th>
          <th className="num">Donations accepted</th>
          <th className="num">Total kg</th>
          <th className="num">Avg time to pickup</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((r) => (
          <tr key={r.ngo}>
            <td>{r.ngo}</td>
            <td className="num">{r.accepted}</td>
            <td className="num">{formatKg(r.totalKg)}</td>
            <td className="num">
              {r.pickupHours.length > 0
                ? `${(r.pickupHours.reduce((a, b) => a + b, 0) / r.pickupHours.length).toFixed(1)} h`
                : '—'}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}

export default function DonationsPanel({ donations, showMess, onReport, onUpdateStatus }) {
  const [description, setDescription] = useState('')
  const [quantity, setQuantity] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [formError, setFormError] = useState('')

  async function handleReport(e) {
    e.preventDefault()
    setFormError('')
    const qty = Number(quantity)
    if (!description.trim()) {
      setFormError('Describe what surplus food is available.')
      return
    }
    if (!qty || qty <= 0) {
      setFormError('Enter a quantity greater than zero.')
      return
    }
    setSubmitting(true)
    try {
      await onReport(description.trim(), qty)
      setDescription('')
      setQuantity('')
    } catch (err) {
      setFormError(err.message || 'Could not report surplus. Please try again.')
    } finally {
      setSubmitting(false)
    }
  }

  const totalKg = donations
    .filter((d) => d.status === 'COMPLETED')
    .reduce((sum, d) => sum + d.quantityKg, 0)

  return (
    <div>
      {onReport && (
        <div className="panel">
          <h2>Report surplus food</h2>
          <form onSubmit={handleReport}>
            <div className="form-grid">
              <div className="field">
                <label>Description</label>
                <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="e.g. Surplus rice and dal from lunch" />
              </div>
              <div className="field">
                <label>Quantity (kg)</label>
                <input type="number" min="0" step="0.5" value={quantity} onChange={(e) => setQuantity(e.target.value)} />
              </div>
            </div>
            {formError && <div className="error-box">{formError}</div>}
            <div className="form-actions">
              <button type="submit" className="primary" disabled={submitting}>
                {submitting ? 'Reporting…' : 'Report surplus'}
              </button>
            </div>
          </form>
        </div>
      )}

      <div className="kpi-row">
        <div className="kpi">
          <div className="kpi-label">Total kg donated (completed)</div>
          <div className="kpi-value">{formatKg(totalKg)}</div>
        </div>
        <div className="kpi">
          <div className="kpi-label">Meals-worth donated</div>
          <div className="kpi-value">{formatNumber(totalKg / KG_PER_MEAL)}</div>
        </div>
      </div>

      <div className="panel">
        <h2>Donations</h2>
        {donations.length === 0 ? (
          <EmptyState>No donations reported yet. Use the form above when there is surplus food.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                {showMess && <th>Mess</th>}
                <th>Description</th>
                <th className="num">Quantity</th>
                <th>NGO</th>
                <th>Status</th>
                <th>Pickup</th>
                <th>Reported</th>
                {onUpdateStatus && <th>Action</th>}
              </tr>
            </thead>
            <tbody>
              {donations.map((d) => {
                // Only open donations have a pickup to wait for; finished ones just show the time.
                const open = !['PICKED_UP', 'COMPLETED', 'CANCELLED'].includes(d.status)
                const countdown = open ? pickupCountdown(d.pickupTime) : null
                return (
                  <tr key={d.id}>
                    {showMess && <td className="nowrap">{d.messName}</td>}
                    <td style={{ minWidth: 160 }}>{d.description}</td>
                    <td className="num">{formatKg(d.quantityKg)}</td>
                    <td className="nowrap">{d.ngoName || '—'}</td>
                    <td><DonationStepper status={d.status} /></td>
                    <td>
                      {countdown ? (
                        countdown.overdue
                          ? <span className="badge badge-tone-red">{countdown.text}</span>
                          : <span className="badge badge-tone-sky">in {countdown.text}</span>
                      ) : <span className="muted small">{shortDateTime(d.pickupTime)}</span>}
                    </td>
                    <td className="small muted" title={formatDateTime(d.createdAt)}>{shortDateTime(d.createdAt)}</td>
                    {onUpdateStatus && (
                      <td>
                        {NEXT_STATUS[d.status]?.length > 0 ? (
                          <select
                            defaultValue=""
                            onChange={(e) => {
                              if (e.target.value) onUpdateStatus(d.id, e.target.value)
                            }}
                          >
                            <option value="" disabled>Update status…</option>
                            {NEXT_STATUS[d.status].map((s) => (
                              <option key={s} value={s}>{s.replace('_', ' ')}</option>
                            ))}
                          </select>
                        ) : (
                          '—'
                        )}
                      </td>
                    )}
                  </tr>
                )
              })}
            </tbody>
          </table>
        )}
      </div>

      {showMess && (
        <div className="panel">
          <h2>NGO performance</h2>
          <NgoPerformanceTable donations={donations} />
        </div>
      )}
    </div>
  )
}
