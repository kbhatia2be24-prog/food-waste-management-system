const LABELS = {
  LOW: 'Low risk',
  MEDIUM: 'Medium risk',
  HIGH: 'High risk',
  SHORTAGE: 'Shortage risk',
  UNKNOWN: 'Unknown'
}

const CLASSES = {
  LOW: 'badge-low',
  MEDIUM: 'badge-medium',
  HIGH: 'badge-high',
  SHORTAGE: 'badge-shortage',
  UNKNOWN: 'badge-unknown'
}

export default function RiskBadge({ risk }) {
  const cls = CLASSES[risk] || 'badge-unknown'
  const label = LABELS[risk] || risk
  return <span className={`badge ${cls}`}>{label}</span>
}
