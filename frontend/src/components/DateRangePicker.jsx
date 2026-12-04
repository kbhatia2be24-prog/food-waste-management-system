import { useEffect, useRef, useState } from 'react'
import { Calendar, ChevronDown } from 'lucide-react'
import { RANGE_PRESETS, useAppContext } from '../context/AppContext.jsx'

export default function DateRangePicker() {
  const { rangePreset, setRangePreset, dateRange } = useAppContext()
  const [open, setOpen] = useState(false)
  const [customStart, setCustomStart] = useState(dateRange.start)
  const [customEnd, setCustomEnd] = useState(dateRange.end)
  const ref = useRef(null)

  useEffect(() => {
    function onClickOutside(e) {
      if (ref.current && !ref.current.contains(e.target)) setOpen(false)
    }
    document.addEventListener('mousedown', onClickOutside)
    return () => document.removeEventListener('mousedown', onClickOutside)
  }, [])

  function applyCustom() {
    setRangePreset('custom', { start: customStart, end: customEnd })
    setOpen(false)
  }

  return (
    <div className="date-range-picker" ref={ref}>
      <button className="date-range-trigger" onClick={() => setOpen((v) => !v)}>
        <Calendar size={14} />
        <span>{dateRange.label}</span>
        <ChevronDown size={14} />
      </button>
      {open && (
        <div className="date-range-dropdown">
          {RANGE_PRESETS.filter((p) => p.key !== 'custom').map((p) => (
            <div
              key={p.key}
              className={`date-range-option ${rangePreset === p.key ? 'active' : ''}`}
              onClick={() => { setRangePreset(p.key); setOpen(false) }}
            >
              {p.label}
            </div>
          ))}
          <div className="date-range-custom">
            <label>Custom range</label>
            <div style={{ display: 'flex', gap: 6 }}>
              <input type="date" value={customStart} onChange={(e) => setCustomStart(e.target.value)} />
              <input type="date" value={customEnd} onChange={(e) => setCustomEnd(e.target.value)} />
            </div>
            <button className="primary" style={{ marginTop: 8, width: '100%' }} onClick={applyCustom}>Apply</button>
          </div>
        </div>
      )}
    </div>
  )
}
