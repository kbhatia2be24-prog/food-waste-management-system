import { XCircle } from 'lucide-react'

const STAGES = ['REPORTED', 'NGO_NOTIFIED', 'ACCEPTED', 'PICKED_UP', 'COMPLETED']
const STAGE_LABELS = { REPORTED: 'Reported', NGO_NOTIFIED: 'NGO notified', ACCEPTED: 'Accepted', PICKED_UP: 'Picked up', COMPLETED: 'Completed' }

/** Compact 5-stage progress: a dot per stage, plus the current stage's name. */
export default function DonationStepper({ status }) {
  if (status === 'CANCELLED') {
    return (
      <div className="stepper">
        <div className="stepper-step cancelled"><XCircle size={12} /> Cancelled</div>
      </div>
    )
  }

  const currentIndex = STAGES.indexOf(status)
  const complete = status === 'COMPLETED'
  return (
    <div className="stepper stepper-compact" aria-label={`Status: ${STAGE_LABELS[status] || status} (step ${currentIndex + 1} of ${STAGES.length})`}>
      <div className="stepper-dots">
        {STAGES.map((stage, i) => (
          <span key={stage} className="stepper-dot-wrap">
            <span
              className={`stepper-dot ${i < currentIndex || complete ? 'done' : i === currentIndex ? 'current' : ''}`}
              title={STAGE_LABELS[stage]}
            />
            {i < STAGES.length - 1 && <span className={`stepper-connector ${i < currentIndex ? 'done' : ''}`} />}
          </span>
        ))}
      </div>
      <span className={`stepper-label ${complete ? 'done' : ''}`}>{STAGE_LABELS[status] || status}</span>
    </div>
  )
}
