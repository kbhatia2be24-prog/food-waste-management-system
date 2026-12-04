import { useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { Search, CornerDownLeft, ArrowUp, ArrowDown, ArrowRight } from 'lucide-react'

// Subsequence match with a bonus for contiguous / word-start hits. Returns -1 for no match.
function score(text, query) {
  if (!query) return 0
  const t = text.toLowerCase()
  const q = query.toLowerCase().trim()
  if (!q) return 0
  const idx = t.indexOf(q)
  if (idx !== -1) return 1000 - idx * 2 + (idx === 0 || t[idx - 1] === ' ' ? 200 : 0)
  let ti = 0
  let s = 0
  for (const ch of q) {
    if (ch === ' ') continue
    const found = t.indexOf(ch, ti)
    if (found === -1) return -1
    s += found === ti ? 10 : 1
    ti = found + 1
  }
  return s
}

export default function CommandPalette({ open, onClose, navItems, actions, commands }) {
  const navigate = useNavigate()
  const [query, setQuery] = useState('')
  const [active, setActive] = useState(0)
  const inputRef = useRef(null)
  const listRef = useRef(null)

  useEffect(() => {
    if (open) {
      setQuery('')
      setActive(0)
      setTimeout(() => inputRef.current?.focus(), 10)
    }
  }, [open])

  const groups = useMemo(() => {
    const make = (items, group, toRun) =>
      items
        .map((item) => ({
          ...item,
          group,
          run: toRun(item),
          s: Math.max(score(item.label, query), score(`${item.section || ''} ${item.keywords || ''}`, query) - 50)
        }))
        .filter((i) => i.s >= 0)
        .sort((a, b) => (query ? b.s - a.s : 0))

    const pages = make(navItems, 'Pages', (i) => () => navigate(i.to))
    const quick = make(actions, 'Quick actions', (i) => () => navigate(i.to))
    const system = make(commands, 'Preferences', (i) => i.run)
    return [quick, pages, system].filter((g) => g.length > 0)
  }, [navItems, actions, commands, query, navigate])

  const flat = useMemo(() => groups.flat(), [groups])

  useEffect(() => {
    setActive(0)
  }, [query])

  useEffect(() => {
    const el = listRef.current?.querySelector(`[data-index="${active}"]`)
    el?.scrollIntoView({ block: 'nearest' })
  }, [active])

  if (!open) return null

  function execute(item) {
    onClose()
    setTimeout(() => item.run(), 0)
  }

  function onKeyDown(e) {
    if (e.key === 'ArrowDown') {
      e.preventDefault()
      setActive((a) => (flat.length ? (a + 1) % flat.length : 0))
    } else if (e.key === 'ArrowUp') {
      e.preventDefault()
      setActive((a) => (flat.length ? (a - 1 + flat.length) % flat.length : 0))
    } else if (e.key === 'Enter') {
      e.preventDefault()
      if (flat[active]) execute(flat[active])
    } else if (e.key === 'Escape') {
      e.preventDefault()
      onClose()
    }
  }

  let index = -1
  return (
    <div className="cmdk-overlay" onMouseDown={onClose}>
      <div className="cmdk" role="dialog" aria-label="Command palette" onMouseDown={(e) => e.stopPropagation()} onKeyDown={onKeyDown}>
        <div className="cmdk-input">
          <Search size={18} />
          <input
            ref={inputRef}
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Search pages, actions, settings…"
            aria-label="Search commands"
          />
          <kbd>Esc</kbd>
        </div>
        <div className="cmdk-list" ref={listRef}>
          {flat.length === 0 && <div className="cmdk-empty">No results for “{query}”.</div>}
          {groups.map((group) => (
            <div key={group[0].group}>
              <div className="cmdk-group">{group[0].group}</div>
              {group.map((item) => {
                index += 1
                const i = index
                const Icon = item.icon || ArrowRight
                return (
                  <div
                    key={`${item.group}-${item.label}`}
                    data-index={i}
                    className={`cmdk-item ${i === active ? 'active' : ''}`}
                    onMouseMove={() => setActive(i)}
                    onClick={() => execute(item)}
                  >
                    <span className="cmdk-icon"><Icon size={16} /></span>
                    <span>{item.label}</span>
                    <span className="cmdk-hint">
                      {item.key && <><kbd>G</kbd><kbd>{item.key.toUpperCase()}</kbd></>}
                      {item.hint && item.hint.map((k) => <kbd key={k}>{k}</kbd>)}
                      {item.section && !item.key && <span>{item.section}</span>}
                    </span>
                  </div>
                )
              })}
            </div>
          ))}
        </div>
        <div className="cmdk-footer">
          <span><kbd><ArrowUp size={10} /></kbd><kbd><ArrowDown size={10} /></kbd> navigate</span>
          <span><kbd><CornerDownLeft size={10} /></kbd> open</span>
          <span><kbd>?</kbd> all shortcuts</span>
        </div>
      </div>
    </div>
  )
}
