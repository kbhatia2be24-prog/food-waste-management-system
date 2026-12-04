import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, ErrorBox } from '../../components/StateViews.jsx'
import { formatDateTime } from '../../utils/format.js'
import DataTable from '../../components/DataTable.jsx'

export default function AuditLog() {
  const [action, setAction] = useState('')
  const [entity, setEntity] = useState('')
  const [role, setRole] = useState('')
  const [entries, setEntries] = useState(null)
  const [error, setError] = useState('')

  async function load() {
    setError('')
    try {
      const params = { limit: 500 }
      if (action) params.action = action
      if (entity) params.entity = entity
      if (role) params.role = role
      const res = await client.get('/admin/audit-log', { params })
      setEntries(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [action, entity, role])

  const columns = [
    { key: 'timestamp', label: 'Time', render: (r) => formatDateTime(r.timestamp), sortValue: (r) => r.timestamp },
    { key: 'userName', label: 'User' },
    { key: 'role', label: 'Role' },
    { key: 'action', label: 'Action' },
    { key: 'entity', label: 'Entity' },
    { key: 'entityId', label: 'Entity ID' },
    { key: 'details', label: 'Details' }
  ]

  if (error && entries === null) return <ErrorBox message={error} />
  if (entries === null) return <LoadingState label="Loading audit log…" />

  return (
    <div>
      <h1>Audit log</h1>
      <p className="page-subtitle">Logins, predictions, daily entries, menu changes, donation status changes, record edits and retrains.</p>
      {error && <ErrorBox message={error} />}

      <div className="panel">
        <div className="form-grid">
          <div className="field">
            <label>Action</label>
            <input value={action} onChange={(e) => setAction(e.target.value)} placeholder="e.g. LOGIN" />
          </div>
          <div className="field">
            <label>Entity</label>
            <input value={entity} onChange={(e) => setEntity(e.target.value)} placeholder="e.g. Donation" />
          </div>
          <div className="field">
            <label>Role</label>
            <select value={role} onChange={(e) => setRole(e.target.value)}>
              <option value="">All roles</option>
              <option value="ADMIN">Admin</option>
              <option value="MESS_MANAGER">Mess manager</option>
              <option value="STUDENT">Student</option>
            </select>
          </div>
        </div>
      </div>

      <div className="panel">
        <DataTable columns={columns} rows={entries} exportFilename="audit-log" pageSize={20} />
      </div>
    </div>
  )
}
