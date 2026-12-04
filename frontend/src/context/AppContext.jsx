import { createContext, useContext, useMemo, useState, useCallback } from 'react'
import { localIsoDate } from '../utils/mealCutoff.js'

const AppContext = createContext(null)

export const RANGE_PRESETS = [
  { key: '7d', label: '7 days', days: 7 },
  { key: '30d', label: '30 days', days: 30 },
  { key: '90d', label: '90 days', days: 90 },
  { key: '12m', label: '12 months', days: 365 },
  { key: 'custom', label: 'Custom', days: null }
]

function isoDaysAgo(days) {
  const d = new Date()
  d.setDate(d.getDate() - days)
  return localIsoDate(d)
}

function todayIso() {
  return localIsoDate()
}

function computeRange(presetKey, custom) {
  if (presetKey === 'custom' && custom?.start && custom?.end) {
    return { start: custom.start, end: custom.end, label: `${custom.start} to ${custom.end}` }
  }
  const preset = RANGE_PRESETS.find((p) => p.key === presetKey) || RANGE_PRESETS[1]
  return { start: isoDaysAgo(preset.days), end: todayIso(), label: preset.label }
}

export function AppProvider({ children }) {
  const [rangePreset, setRangePresetState] = useState('30d')
  const [customRange, setCustomRange] = useState(null)
  const [selectedMessId, setSelectedMessId] = useState(null) // null = all messes (admin) / n/a (manager)

  const dateRange = useMemo(() => computeRange(rangePreset, customRange), [rangePreset, customRange])

  const setRangePreset = useCallback((key, custom) => {
    setRangePresetState(key)
    if (key === 'custom' && custom) setCustomRange(custom)
  }, [])

  const value = useMemo(() => ({
    rangePreset, setRangePreset, dateRange, selectedMessId, setSelectedMessId
  }), [rangePreset, setRangePreset, dateRange, selectedMessId])

  return <AppContext.Provider value={value}>{children}</AppContext.Provider>
}

export function useAppContext() {
  const ctx = useContext(AppContext)
  if (!ctx) throw new Error('useAppContext must be used within AppProvider')
  return ctx
}
