import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox, EmptyState } from '../../components/StateViews.jsx'
import { formatDate, formatPercent, titleCase } from '../../utils/format.js'
import { Badge } from '../../components/ui.jsx'
import { useToast } from '../../context/ToastContext.jsx'
import { ScanSearch, ShieldCheck } from 'lucide-react'
import { useAppContext } from '../../context/AppContext.jsx'

export default function AdminAnomalies() {
  const { selectedMessId } = useAppContext()
  const [anomalies, setAnomalies] = useState(null)
  const [error, setError] = useState('')
  const [scanning, setScanning] = useState(false)
  const toast = useToast()

  async function scan(announce = true) {
    setScanning(true)
    setError('')
    try {
      const res = await client.get('/admin/anomalies', {
        params: { notify: true, messId: selectedMessId ?? undefined }
      })
      setAnomalies(res.data)
      const flagged = res.data.filter((a) => a.anomaly).length
      if (announce) toast.info(flagged > 0 ? `${flagged} meal(s) flagged with unusual waste.` : 'No unusual waste found in the last 90 days.')
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setScanning(false)
    }
  }

  useEffect(() => {
    scan(false)
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedMessId])

  const flagged = anomalies ? anomalies.filter((a) => a.anomaly).sort((a, b) => b.anomalyScore - a.anomalyScore) : []

  return (
    <div>
      <h1>Unusual waste</h1>
      <p className="page-subtitle">Meals flagged by anomaly detection (IsolationForest) over the last 90 days of waste records.</p>
      {error && <ErrorBox message={error} />}

      <div className="form-actions" style={{ marginBottom: 16 }}>
        <button className="primary" disabled={scanning} onClick={() => scan()}>
          <ScanSearch size={15} className={scanning ? 'spin' : ''} /> {scanning ? 'Scanning…' : 'Scan for anomalies'}
        </button>
      </div>

      {anomalies === null ? (
        <LoadingState label="Scanning waste records…" />
      ) : flagged.length === 0 ? (
        <EmptyState icon={ShieldCheck}>No unusual waste patterns found.</EmptyState>
      ) : (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>Date</th>
                <th>Mess</th>
                <th>Meal</th>
                <th className="num">Waste / student</th>
                <th className="num">Waste %</th>
                <th className="num">Anomaly score</th>
                <th>Likely reason</th>
              </tr>
            </thead>
            <tbody>
              {flagged.map((a, i) => (
                <tr key={i}>
                  <td>{formatDate(a.date)}</td>
                  <td>{a.mess}</td>
                  <td>{titleCase(a.mealType)}</td>
                  <td className="num">{a.wastePerStudent.toFixed(3)} kg</td>
                  <td className="num">{formatPercent(a.wastePercent)}</td>
                  <td className="num">
                    <span className="row" style={{ justifyContent: 'flex-end' }}>
                      <span className="cover-bar-track" style={{ width: 60 }}><div style={{ width: `${Math.min(100, a.anomalyScore * 100)}%`, background: 'var(--red)' }} /></span>
                      {a.anomalyScore.toFixed(2)}
                    </span>
                  </td>
                  <td><Badge tone="red">{a.likelyReason}</Badge></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
