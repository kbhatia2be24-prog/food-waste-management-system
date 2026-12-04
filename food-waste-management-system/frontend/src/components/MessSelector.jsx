import { useEffect, useState } from 'react'
import client from '../api/client.js'
import { useAppContext } from '../context/AppContext.jsx'

export default function MessSelector() {
  const { selectedMessId, setSelectedMessId } = useAppContext()
  const [messes, setMesses] = useState([])

  useEffect(() => {
    client.get('/admin/messes').then((res) => setMesses(res.data)).catch(() => setMesses([]))
  }, [])

  return (
    <div className="mess-selector">
      <select value={selectedMessId ?? ''} onChange={(e) => setSelectedMessId(e.target.value ? Number(e.target.value) : null)}>
        <option value="">All messes</option>
        {messes.map((m) => (
          <option key={m.id} value={m.id}>{m.name}</option>
        ))}
      </select>
    </div>
  )
}
