import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import DonationsPanel from '../../components/DonationsPanel.jsx'

export default function ManagerDonations() {
  const [donations, setDonations] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const res = await client.get('/manager/donations')
      setDonations(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
  }, [])

  async function handleReport(description, quantityKg) {
    try {
      await client.post('/manager/donations', { description, quantityKg })
      await load()
    } catch (err) {
      throw new Error(apiErrorMessage(err))
    }
  }

  async function handleUpdateStatus(id, status) {
    setError('')
    try {
      await client.patch(`/manager/donations/${id}/status`, { status })
      await load()
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  if (error && donations === null) return <ErrorBox message={error} />
  if (donations === null) return <LoadingState label="Loading donations…" />

  return (
    <div>
      <h1>Donations</h1>
      <p className="page-subtitle">Report surplus food and track its progress through to pickup.</p>
      {error && <ErrorBox message={error} />}
      <DonationsPanel donations={donations} showMess={false} onReport={handleReport} onUpdateStatus={handleUpdateStatus} />
    </div>
  )
}
