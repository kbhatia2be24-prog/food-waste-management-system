import { useEffect, useState } from 'react'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import { useAppContext } from '../../context/AppContext.jsx'

function StudentsPanel({ messes }) {
  const { selectedMessId } = useAppContext()
  const [students, setStudents] = useState(null)
  const [error, setError] = useState('')
  const [form, setForm] = useState({ name: '', email: '', password: '', rollNumber: '', messId: '' })
  const [creating, setCreating] = useState(false)

  async function load() {
    setError('')
    try {
      const res = await client.get('/admin/students', { params: { messId: selectedMessId ?? undefined } })
      setStudents(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [selectedMessId])

  async function handleCreate(e) {
    e.preventDefault()
    setError('')
    if (!form.name || !form.email || !form.password || !form.rollNumber || !form.messId) {
      setError('Fill in every field to add a student.')
      return
    }
    setCreating(true)
    try {
      await client.post('/admin/students', { ...form, messId: Number(form.messId) })
      setForm({ name: '', email: '', password: '', rollNumber: '', messId: '' })
      await load()
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setCreating(false)
    }
  }

  async function toggleActive(student) {
    try {
      await client.put(`/admin/students/${student.studentId}`, { active: !student.active })
      await load()
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  async function reassignMess(student, messId) {
    try {
      await client.put(`/admin/students/${student.studentId}`, { messId: Number(messId) })
      await load()
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  if (error && students === null) return <ErrorBox message={error} />
  if (students === null) return <LoadingState label="Loading students…" />

  return (
    <div>
      <div className="panel">
        <h2>Add a student</h2>
        <form onSubmit={handleCreate}>
          <div className="form-grid">
            <div className="field">
              <label>Name</label>
              <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            </div>
            <div className="field">
              <label>Email</label>
              <input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
            </div>
            <div className="field">
              <label>Password</label>
              <input type="password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} />
            </div>
            <div className="field">
              <label>Roll number</label>
              <input value={form.rollNumber} onChange={(e) => setForm({ ...form, rollNumber: e.target.value })} />
            </div>
            <div className="field">
              <label>Mess</label>
              <select value={form.messId} onChange={(e) => setForm({ ...form, messId: e.target.value })}>
                <option value="">Select mess</option>
                {messes.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
              </select>
            </div>
          </div>
          {error && <ErrorBox message={error} />}
          <div className="form-actions">
            <button type="submit" className="primary" disabled={creating}>
              {creating ? 'Adding…' : 'Add student'}
            </button>
          </div>
        </form>
      </div>

      <div className="panel">
        <h2>Students</h2>
        {students.length === 0 ? (
          <EmptyState>No students yet.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th>Email</th>
                <th>Roll number</th>
                <th>Mess</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {students.map((s) => (
                <tr key={s.studentId}>
                  <td>{s.name}</td>
                  <td>{s.email}</td>
                  <td>{s.rollNumber}</td>
                  <td>
                    <select value={s.messId || ''} onChange={(e) => reassignMess(s, e.target.value)}>
                      {messes.map((m) => <option key={m.id} value={m.id}>{m.name}</option>)}
                    </select>
                  </td>
                  <td>{s.active ? 'Active' : 'Deactivated'}</td>
                  <td><button onClick={() => toggleActive(s)}>{s.active ? 'Deactivate' : 'Reactivate'}</button></td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}

function MessesPanel({ messes, onChanged }) {
  const [form, setForm] = useState({ name: '', registeredStudents: '', costPerKg: '' })
  const [error, setError] = useState('')
  const [creating, setCreating] = useState(false)

  async function handleCreate(e) {
    e.preventDefault()
    setError('')
    if (!form.name || !form.registeredStudents || !form.costPerKg) {
      setError('Fill in every field to add a mess.')
      return
    }
    setCreating(true)
    try {
      await client.post('/admin/messes', {
        name: form.name,
        registeredStudents: Number(form.registeredStudents),
        costPerKg: Number(form.costPerKg)
      })
      setForm({ name: '', registeredStudents: '', costPerKg: '' })
      await onChanged()
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setCreating(false)
    }
  }

  async function updateMess(mess, patch) {
    try {
      await client.put(`/admin/messes/${mess.id}`, { ...mess, ...patch })
      await onChanged()
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  return (
    <div>
      <div className="panel">
        <h2>Add a mess</h2>
        <form onSubmit={handleCreate}>
          <div className="form-grid">
            <div className="field">
              <label>Name</label>
              <input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            </div>
            <div className="field">
              <label>Registered students</label>
              <input type="number" min="0" value={form.registeredStudents} onChange={(e) => setForm({ ...form, registeredStudents: e.target.value })} />
            </div>
            <div className="field">
              <label>Cost per kg (INR)</label>
              <input type="number" min="0" step="0.5" value={form.costPerKg} onChange={(e) => setForm({ ...form, costPerKg: e.target.value })} />
            </div>
          </div>
          {error && <ErrorBox message={error} />}
          <div className="form-actions">
            <button type="submit" className="primary" disabled={creating}>
              {creating ? 'Adding…' : 'Add mess'}
            </button>
          </div>
        </form>
      </div>

      <div className="panel">
        <h2>Messes</h2>
        {messes.length === 0 ? (
          <EmptyState>No messes configured yet.</EmptyState>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Name</th>
                <th className="num">Registered students</th>
                <th className="num">Cost per kg (INR)</th>
              </tr>
            </thead>
            <tbody>
              {messes.map((m) => (
                <tr key={m.id}>
                  <td>
                    <input
                      defaultValue={m.name}
                      onBlur={(e) => e.target.value !== m.name && updateMess(m, { name: e.target.value })}
                    />
                  </td>
                  <td className="num">
                    <input
                      type="number" style={{ width: 100, textAlign: 'right' }}
                      defaultValue={m.registeredStudents}
                      onBlur={(e) => Number(e.target.value) !== m.registeredStudents && updateMess(m, { registeredStudents: Number(e.target.value) })}
                    />
                  </td>
                  <td className="num">
                    <input
                      type="number" step="0.5" style={{ width: 100, textAlign: 'right' }}
                      defaultValue={m.costPerKg}
                      onBlur={(e) => Number(e.target.value) !== m.costPerKg && updateMess(m, { costPerKg: Number(e.target.value) })}
                    />
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  )
}

export default function AdminRecords() {
  const [tab, setTab] = useState('students')
  const [messes, setMesses] = useState(null)
  const [error, setError] = useState('')

  async function loadMesses() {
    setError('')
    try {
      const res = await client.get('/admin/messes')
      setMesses(res.data)
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    loadMesses()
  }, [])

  if (error && messes === null) return <ErrorBox message={error} />
  if (messes === null) return <LoadingState label="Loading records…" />

  return (
    <div>
      <h1>Records</h1>
      <p className="page-subtitle">Manage students and messes.</p>
      <div className="tabs">
        <div className={`tab ${tab === 'students' ? 'active' : ''}`} onClick={() => setTab('students')}>Students</div>
        <div className={`tab ${tab === 'messes' ? 'active' : ''}`} onClick={() => setTab('messes')}>Messes</div>
      </div>
      {tab === 'students' ? <StudentsPanel messes={messes} /> : <MessesPanel messes={messes} onChanged={loadMesses} />}
    </div>
  )
}
