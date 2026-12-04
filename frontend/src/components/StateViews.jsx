import { AlertCircle, Inbox } from 'lucide-react'
import { Skeleton } from './ui.jsx'

// Skeleton that roughly matches a dashboard page, so content doesn't "jump" when data lands.
export function LoadingState({ label = 'Loading…', compact }) {
  return (
    <div className="loading-state" aria-busy="true" aria-live="polite">
      <div className="loading-label"><span className="spinner" />{label}</div>
      {!compact && (
        <>
          <div className="kpi-row">
            {[0, 1, 2, 3].map((i) => (
              <div key={i} className="skeleton-card">
                <Skeleton height={12} width="45%" style={{ marginBottom: 14 }} />
                <Skeleton height={26} width="70%" />
              </div>
            ))}
          </div>
          <div className="skeleton-card" style={{ marginBottom: 20 }}>
            <Skeleton height={14} width="30%" style={{ marginBottom: 18 }} />
            <Skeleton height={180} />
          </div>
          <div className="skeleton-card">
            {[0, 1, 2, 3].map((i) => <Skeleton key={i} height={14} style={{ marginBottom: 12 }} />)}
          </div>
        </>
      )}
    </div>
  )
}

export function EmptyState({ children, icon: Icon = Inbox }) {
  return (
    <div className="empty-state">
      <div className="empty-state-icon"><Icon size={24} /></div>
      <div>{children}</div>
    </div>
  )
}

export function ErrorBox({ message }) {
  if (!message) return null
  return (
    <div className="error-box" role="alert">
      <AlertCircle size={17} style={{ flexShrink: 0, marginTop: 1 }} />
      <span>{message}</span>
    </div>
  )
}
