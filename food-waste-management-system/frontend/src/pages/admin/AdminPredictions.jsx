import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import { formatDate, formatDateTime, formatKg, titleCase } from '../../utils/format.js'
import RiskBadge from '../../components/RiskBadge.jsx'
import DataTable from '../../components/DataTable.jsx'

const RISKS = ['LOW', 'MEDIUM', 'HIGH', 'SHORTAGE', 'UNKNOWN']
const SOURCES = ['MODEL', 'FALLBACK']

export default function AdminPredictions() {
  const [messes, setMesses] = useState([])
  const [messId, setMessId] = useState('')
  const [date, setDate] = useState('')
  const [risk, setRisk] = useState('')
  const [source, setSource] = useState('')
  const [predictions, setPredictions] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    client.get('/admin/messes').then((res) => setMesses(res.data)).catch(() => setMesses([]))
  }, [])

  async function load() {
    setError('')
    try {
      const params = { limit: 300 }
      if (messId) params.messId = messId
      if (date) params.date = date
      if (risk) params.risk = risk
      if (source) params.source = source
      const res = await client.get('/admin/predictions', { params })
      setPredictions(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [messId, date, risk, source])

  const columns = [
    { key: 'messName', label: 'Mess' },
    { key: 'mealType', label: 'Meal', render: (r) => titleCase(r.mealType) },
    { key: 'mealDate', label: 'Date', render: (r) => formatDate(r.mealDate), sortValue: (r) => r.mealDate },
    { key: 'predictedAttendance', label: 'Predicted', numeric: true },
    { key: 'recommendedKg', label: 'Recommended', numeric: true, render: (r) => formatKg(r.recommendedKg) },
    { key: 'risk', label: 'Risk', render: (r) => <RiskBadge risk={r.risk} /> },
    { key: 'source', label: 'Source', render: (r) => titleCase(r.source) },
    { key: 'createdAt', label: 'Requested', render: (r) => formatDateTime(r.createdAt), sortValue: (r) => r.createdAt }
  ]

  if (error && predictions === null) return <ErrorBox message={error} />
  if (predictions === null) return <LoadingState label="Loading predictions…" />

  return (
    <div>
      <h1>Predictions</h1>
      <p className="page-subtitle">Every prediction requested across all messes.</p>
      {error && <ErrorBox message={error} />}

      <div className="panel">
        <div className="form-grid">
          <div className="field">
            <label>Mess</label>
            <select value={messId} onChange={(e) => setMessId(e.target.value)}>
              <option value="">All messes</option>
              {messes.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Date</label>
            <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
          </div>
          <div className="field">
            <label>Risk</label>
            <select value={risk} onChange={(e) => setRisk(e.target.value)}>
              <option value="">All risks</option>
              {RISKS.map((r) => <option key={r} value={r}>{titleCase(r)}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Source</label>
            <select value={source} onChange={(e) => setSource(e.target.value)}>
              <option value="">All sources</option>
              {SOURCES.map((s) => <option key={s} value={s}>{titleCase(s)}</option>)}
            </select>
          </div>
        </div>
      </div>

      <div className="panel">
        <DataTable columns={columns} rows={predictions} exportFilename="predictions" />
      </div>
    </div>
  )
}
