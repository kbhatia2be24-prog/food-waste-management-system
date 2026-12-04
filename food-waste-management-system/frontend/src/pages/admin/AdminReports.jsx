import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { localIsoDate } from '../../utils/mealCutoff.js'
import { ErrorBox } from '../../components/StateViews.jsx'
import { FileSpreadsheet, IndianRupee, Download } from 'lucide-react'

function todayIso() {
  return localIsoDate()
}

function monthAgoIso() {
  const d = new Date()
  d.setDate(d.getDate() - 30)
  return localIsoDate(d)
}

export default function AdminReports() {
  const [messes, setMesses] = useState([])
  const [messId, setMessId] = useState('')
  const [start, setStart] = useState(monthAgoIso())
  const [end, setEnd] = useState(todayIso())
  const [error, setError] = useState('')
  const [downloading, setDownloading] = useState('')

  useEffect(() => {
    client.get('/admin/messes').then((res) => setMesses(res.data)).catch(() => setMesses([]))
  }, [])

  async function download(kind) {
    setError('')
    setDownloading(kind)
    try {
      const params = { start, end }
      if (messId) params.messId = messId
      const res = await client.get(`/admin/reports/${kind}.csv`, { params, responseType: 'blob' })
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'text/csv' }))
      const link = document.createElement('a')
      link.href = url
      link.setAttribute('download', `${kind}-report-${start}-to-${end}.csv`)
      document.body.appendChild(link)
      link.click()
      link.remove()
      window.URL.revokeObjectURL(url)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setDownloading('')
    }
  }

  return (
    <div>
      <h1>Reports</h1>
      <p className="page-subtitle">Download operational and financial reports as CSV for a date range.</p>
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
            <label>Start date</label>
            <input type="date" value={start} onChange={(e) => setStart(e.target.value)} />
          </div>
          <div className="field">
            <label>End date</label>
            <input type="date" value={end} onChange={(e) => setEnd(e.target.value)} />
          </div>
        </div>
        {error && <ErrorBox message={error} />}
      </div>

      <div className="panel-row">
        {[
          { kind: 'operational', title: 'Operational report', icon: FileSpreadsheet, tone: 'sky', text: 'Prepared, served and wasted quantities per meal, with attendance and prediction accuracy.' },
          { kind: 'financial', title: 'Financial report', icon: IndianRupee, tone: 'violet', text: 'Cost of waste and money saved per mess, using each mess’s cost per kg.' }
        ].map((r) => (
          <div className={`panel tone-${r.tone}`} key={r.kind}>
            <div className="kpi-icon" style={{ marginBottom: 14 }}><r.icon size={18} /></div>
            <h2 style={{ marginBottom: 6 }}>{r.title}</h2>
            <p className="muted small" style={{ marginTop: 0 }}>{r.text}</p>
            <button className="primary" disabled={downloading === r.kind} onClick={() => download(r.kind)}>
              <Download size={15} /> {downloading === r.kind ? 'Preparing…' : 'Download CSV'}
            </button>
          </div>
        ))}
      </div>
    </div>
  )
}
