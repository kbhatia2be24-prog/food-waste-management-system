import { useState } from 'react'
import { Star } from 'lucide-react'

export default function StarRating({ value, onChange }) {
  const [hover, setHover] = useState(0)
  return (
    <div className="stars" style={{ display: 'inline-flex', gap: 2 }}>
      {[1, 2, 3, 4, 5].map((n) => (
        <Star
          key={n}
          size={20}
          fill={n <= (hover || value) ? 'var(--amber)' : 'none'}
          stroke="var(--amber)"
          style={{ cursor: 'pointer' }}
          onMouseEnter={() => setHover(n)}
          onMouseLeave={() => setHover(0)}
          onClick={() => onChange(n)}
        />
      ))}
    </div>
  )
}
