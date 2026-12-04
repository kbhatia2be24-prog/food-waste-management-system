import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox, EmptyState } from '../../components/StateViews.jsx'
import ForecastGrid from '../../components/ForecastGrid.jsx'
import { useAppContext } from '../../context/AppContext.jsx'

export default function AdminForecast() {
  const { selectedMessId } = useAppContext()
  const [messes, setMesses] = useState([])
  const [cells, setCells] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    client.get('/admin/messes').then((res) => setMesses(res.data)).catch((err) => setError(apiErrorMessage(err)))
  }, [])

  useEffect(() => {
    setCells(null)
    setError('')
    // No mess selected means every mess, which is what the endpoint does with no messId. Defaulting
    // to the first mess instead made "All messes" and "Hostel A Mess" draw the same grid.
    client.get('/admin/forecast', { params: { messId: selectedMessId ?? undefined, days: 7 } })
      .then((res) => setCells(res.data))
      .catch((err) => setError(apiErrorMessage(err)))
  }, [selectedMessId])

  return (
    <div>
      <h1>7-day forecast</h1>
      <p className="page-subtitle">
        Predicted attendance and recommended preparation for
        {' '}{messes.find((m) => m.id === selectedMessId)?.name || 'every mess'}. Use the mess selector in the top bar to switch.
      </p>
      {error && <ErrorBox message={error} />}

      <div className="panel">
        {messes.length === 0 ? (
          <EmptyState>No messes configured yet.</EmptyState>
        ) : cells === null ? (
          <LoadingState label="Loading forecast…" />
        ) : (
          <ForecastGrid cells={cells} />
        )}
      </div>
    </div>
  )
}
