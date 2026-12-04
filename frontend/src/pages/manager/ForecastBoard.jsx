import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import ForecastGrid from '../../components/ForecastGrid.jsx'

export default function ForecastBoard() {
  const [cells, setCells] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    client.get('/manager/forecast', { params: { days: 7 } })
      .then((res) => setCells(res.data))
      .catch((err) => setError(apiErrorMessage(err)))
  }, [])

  if (error && cells === null) return <ErrorBox message={error} />
  if (cells === null) return <LoadingState label="Loading forecast…" />

  return (
    <div>
      <h1>7-day forecast</h1>
      <p className="page-subtitle">Predicted attendance and recommended preparation for the week ahead. Click a cell for details.</p>
      {error && <ErrorBox message={error} />}
      <div className="panel">
        <ForecastGrid cells={cells} />
      </div>
    </div>
  )
}
