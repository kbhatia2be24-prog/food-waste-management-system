import { Coffee, Soup, MoonStar, Utensils } from 'lucide-react'

const ICONS = { BREAKFAST: Coffee, LUNCH: Soup, DINNER: MoonStar }

export default function MealIcon({ type, size = 20 }) {
  const Icon = ICONS[type] || Utensils
  return (
    <span className={`meal-emoji ${String(type || '').toLowerCase()}`} aria-hidden="true">
      <Icon size={size} />
    </span>
  )
}
