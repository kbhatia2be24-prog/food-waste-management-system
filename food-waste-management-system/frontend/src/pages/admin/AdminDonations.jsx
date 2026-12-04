import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import DonationsPanel from '../../components/DonationsPanel.jsx'
import { useAppContext } from '../../context/AppContext.jsx'

export default function AdminDonations() {
  const { selectedMessId } = useAppContext()
  const [donations, setDonations] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const res = await client.get('/admin/donations', { params: { messId: selectedMessId ?? undefined } })
      setDonations(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedMessId])

  async function handleUpdateStatus(id, status) {
    setError('')
    try {
      await client.patch(`/admin/donations/${id}/status`, { status })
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
      <p className="page-subtitle">Surplus food reported by every mess and its progress toward pickup.</p>
      {error && <ErrorBox message={error} />}
      <DonationsPanel donations={donations} showMess={true} onUpdateStatus={handleUpdateStatus} />
    </div>
  )
}
