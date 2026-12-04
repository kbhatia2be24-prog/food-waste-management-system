import { useEffect, useRef, useState } from 'react'
import { Bell, CheckCheck, BellOff } from 'lucide-react'
import client from '../api/client.js'
import { formatDateTime } from '../utils/format.js'

function timeAgo(value) {
  const t = new Date(value).getTime()
  if (Number.isNaN(t)) return formatDateTime(value)
  const mins = Math.round((Date.now() - t) / 60000)
  if (mins < 1) return 'just now'
  if (mins < 60) return `${mins} min ago`
  const hours = Math.round(mins / 60)
  if (hours < 24) return `${hours} h ago`
  const days = Math.round(hours / 24)
  if (days < 7) return `${days} d ago`
  return formatDateTime(value)
}

export default function NotificationsDropdown() {
  const [open, setOpen] = useState(false)
  const [notifications, setNotifications] = useState([])
  const [unreadCount, setUnreadCount] = useState(0)
  const [loading, setLoading] = useState(false)
  const [ringing, setRinging] = useState(false)
  const ref = useRef(null)
  const lastCount = useRef(0)

  async function loadUnreadCount() {
    try {
      const res = await client.get('/notifications/unread-count')
      const count = res.data.unread
      if (count > lastCount.current) {
        setRinging(true)
        setTimeout(() => setRinging(false), 1300)
      }
      lastCount.current = count
      setUnreadCount(count)
    } catch {
      // ignore — bell just shows no count
    }
  }

  async function loadNotifications() {
    setLoading(true)
    try {
      const res = await client.get('/notifications')
      setNotifications(res.data)
    } catch {
      setNotifications([])
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    loadUnreadCount()
    const interval = setInterval(loadUnreadCount, 30000)
    return () => clearInterval(interval)
  }, [])

  useEffect(() => {
    function handleClickOutside(e) {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false)
    }
    function handleKey(e) {
      if (e.key === 'Escape') setOpen(false)
    }
    document.addEventListener('mousedown', handleClickOutside)
    document.addEventListener('keydown', handleKey)
    return () => {
      document.removeEventListener('mousedown', handleClickOutside)
      document.removeEventListener('keydown', handleKey)
    }
  }, [])

  async function toggleOpen() {
    const next = !open
    setOpen(next)
    if (next) await loadNotifications()
  }

  async function markRead(id) {
    try {
      await client.patch(`/notifications/${id}/read`)
      setNotifications((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)))
      setUnreadCount((prev) => {
        lastCount.current = Math.max(0, prev - 1)
        return lastCount.current
      })
    } catch {
      // ignore
    }
  }

  // Uses the existing per-notification endpoint for each unread item.
  async function markAllRead() {
    const unread = notifications.filter((n) => !n.read)
    await Promise.allSettled(unread.map((n) => markRead(n.id)))
  }

  const hasUnread = notifications.some((n) => !n.read)

  return (
    <div className="notif-wrap" ref={ref}>
      <button className={`notif-bell ${ringing ? 'ringing' : ''}`} onClick={toggleOpen} aria-label={`Notifications${unreadCount ? ` (${unreadCount} unread)` : ''}`} aria-expanded={open}>
        <Bell size={18} />
        {unreadCount > 0 && <span className="notif-count">{unreadCount > 9 ? '9+' : unreadCount}</span>}
      </button>
      {open && (
        <div className="notif-dropdown" role="dialog" aria-label="Notifications">
          <div className="notif-head">
            <strong>Notifications</strong>
            {hasUnread && (
              <button className="ghost" style={{ padding: '4px 8px', fontSize: 12 }} onClick={markAllRead}>
                <CheckCheck size={14} /> Mark all read
              </button>
            )}
          </div>
          <div className="notif-list">
            {loading && notifications.length === 0 && <div className="notif-empty"><span className="spinner" style={{ display: 'inline-block' }} /></div>}
            {!loading && notifications.length === 0 && (
              <div className="notif-empty">
                <BellOff size={22} style={{ opacity: 0.5, marginBottom: 6 }} />
                <div>You're all caught up.</div>
              </div>
            )}
            {notifications.map((n) => (
              <div
                key={n.id}
                className={`notif-item ${n.read ? '' : 'unread'}`}
                onClick={() => !n.read && markRead(n.id)}
                style={{ cursor: n.read ? 'default' : 'pointer' }}
                title={n.read ? undefined : 'Click to mark as read'}
              >
                <span className="notif-dot" />
                <div>
                  <div>{n.message}</div>
                  <div className="notif-time" title={formatDateTime(n.createdAt)}>{timeAgo(n.createdAt)}</div>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}
    </div>
  )
}
