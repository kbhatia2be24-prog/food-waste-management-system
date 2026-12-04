// Mirrors the backend's MealTimes: serving times and the 4-hour attendance-change cutoff.
export const SERVING_TIME = { BREAKFAST: [7, 30], LUNCH: [12, 30], DINNER: [19, 30] }
const CUTOFF_HOURS_BEFORE = 4

export function cutoffDate(mealDate, mealType) {
  const [h, m] = SERVING_TIME[mealType] || [12, 0]
  const d = new Date(`${mealDate}T00:00:00`)
  d.setHours(h, m, 0, 0)
  d.setHours(d.getHours() - CUTOFF_HOURS_BEFORE)
  return d
}

export function cutoffCountdownLabel(mealDate, mealType) {
  const cutoff = cutoffDate(mealDate, mealType)
  const diffMs = cutoff.getTime() - Date.now()
  if (diffMs <= 0) return null
  const hours = diffMs / (1000 * 60 * 60)
  if (hours < 1) return `Booking closes in ${Math.round(hours * 60)} min`
  if (hours < 24) return `Booking closes in ${hours.toFixed(1)} h`
  return `Booking closes ${cutoff.toLocaleDateString('en-IN', { day: '2-digit', month: 'short' })}`
}

export function servingDate(mealDate, mealType) {
  const [h, m] = SERVING_TIME[mealType] || [12, 0]
  const d = new Date(`${mealDate}T00:00:00`)
  d.setHours(h, m, 0, 0)
  return d
}

export function servingTimeLabel(mealType) {
  const [h, m] = SERVING_TIME[mealType] || [12, 0]
  const d = new Date()
  d.setHours(h, m, 0, 0)
  return d.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })
}

export function localIsoDate(d = new Date()) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
