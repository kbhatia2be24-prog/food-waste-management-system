import { Suspense, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  ArrowUp, ChevronsLeft, ChevronsRight, Keyboard, LogOut, Menu, Moon, Search, Sun, WifiOff, Building2
} from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { useTheme } from '../context/ThemeContext.jsx'
import NotificationsDropdown from './NotificationsDropdown.jsx'
import DateRangePicker from './DateRangePicker.jsx'
import MessSelector from './MessSelector.jsx'
import CommandPalette from './CommandPalette.jsx'
import BrandMark from './BrandMark.jsx'
import { Modal } from './ui.jsx'
import { LoadingState } from './StateViews.jsx'
import { QUICK_ACTIONS, flattenSections } from '../nav.js'
import { useAutoReveal, useScrollProgress } from '../lib/motion.jsx'

const ROLE_LABEL = { ADMIN: 'Administrator', MESS_MANAGER: 'Mess manager', STUDENT: 'Student' }

function initials(name) {
  if (!name) return '?'
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((p) => p[0].toUpperCase()).join('')
}

function isTypingTarget(el) {
  if (!el) return false
  const tag = el.tagName
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || el.isContentEditable
}

export default function Layout({ sections, showDateRange, showMessSelector }) {
  const { user, logout } = useAuth()
  const { theme, toggleTheme } = useTheme()
  const location = useLocation()
  const navigate = useNavigate()

  const [collapsed, setCollapsed] = useState(() => localStorage.getItem('fwms_sidebar') === 'collapsed')
  const [mobileOpen, setMobileOpen] = useState(false)
  const [paletteOpen, setPaletteOpen] = useState(false)
  const [shortcutsOpen, setShortcutsOpen] = useState(false)
  const [online, setOnline] = useState(typeof navigator === 'undefined' ? true : navigator.onLine)
  const [showTop, setShowTop] = useState(false)

  const contentRef = useRef(null)
  const progressRef = useRef(null)
  const gPressed = useRef(0)

  useAutoReveal(contentRef)
  useScrollProgress(progressRef)

  const navItems = useMemo(() => flattenSections(sections), [sections])
  const currentItem = useMemo(() => {
    const matches = navItems.filter((i) => location.pathname === i.to || location.pathname.startsWith(`${i.to}/`))
    return matches.sort((a, b) => b.to.length - a.to.length)[0]
  }, [navItems, location.pathname])

  const toggleCollapsed = useCallback(() => {
    setCollapsed((c) => {
      localStorage.setItem('fwms_sidebar', c ? 'expanded' : 'collapsed')
      return !c
    })
  }, [])

  // Route change: scroll to top, close mobile nav, update the tab title.
  useEffect(() => {
    window.scrollTo({ top: 0, behavior: 'instant' })
    setMobileOpen(false)
    document.title = currentItem ? `${currentItem.label} · FWMS` : 'FWMS'
  }, [location.pathname, currentItem])

  useEffect(() => {
    const on = () => setOnline(true)
    const off = () => setOnline(false)
    window.addEventListener('online', on)
    window.addEventListener('offline', off)
    let ticking = false
    const onScroll = () => {
      if (ticking) return
      ticking = true
      requestAnimationFrame(() => {
        setShowTop(window.scrollY > 640)
        ticking = false
      })
    }
    window.addEventListener('scroll', onScroll, { passive: true })
    return () => {
      window.removeEventListener('online', on)
      window.removeEventListener('offline', off)
      window.removeEventListener('scroll', onScroll)
    }
  }, [])

  // Global keyboard shortcuts.
  useEffect(() => {
    function onKey(e) {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setPaletteOpen((o) => !o)
        return
      }
      if (e.metaKey || e.ctrlKey || e.altKey || isTypingTarget(e.target) || paletteOpen) return

      if (e.key === '/') {
        e.preventDefault()
        setPaletteOpen(true)
      } else if (e.key === '?') {
        e.preventDefault()
        setShortcutsOpen(true)
      } else if (e.key === '[') {
        toggleCollapsed()
      } else if (e.key === 'D' && e.shiftKey) {
        toggleTheme()
      } else if (e.key.toLowerCase() === 'g' && !e.shiftKey) {
        gPressed.current = Date.now()
      } else if (Date.now() - gPressed.current < 1200) {
        const target = navItems.find((i) => i.key === e.key.toLowerCase())
        gPressed.current = 0
        if (target) {
          e.preventDefault()
          navigate(target.to)
        }
      }
    }
    document.addEventListener('keydown', onKey)
    return () => document.removeEventListener('keydown', onKey)
  }, [navItems, navigate, paletteOpen, toggleCollapsed, toggleTheme])

  const systemCommands = useMemo(() => [
    { label: theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode', icon: theme === 'dark' ? Sun : Moon, run: toggleTheme, hint: ['Shift', 'D'] },
    { label: collapsed ? 'Expand sidebar' : 'Collapse sidebar', icon: collapsed ? ChevronsRight : ChevronsLeft, run: toggleCollapsed, hint: ['['] },
    { label: 'Keyboard shortcuts', icon: Keyboard, run: () => setShortcutsOpen(true), hint: ['?'] },
    { label: 'Log out', icon: LogOut, run: logout, keywords: 'sign out exit' }
  ], [theme, toggleTheme, collapsed, toggleCollapsed, logout])

  const sectionLabel = currentItem?.section

  return (
    <div className={`app-shell ${collapsed ? 'collapsed' : ''} ${mobileOpen ? 'mobile-open' : ''}`}>
      <div className="scroll-progress" ref={progressRef} />
      <div className="sidebar-scrim" onClick={() => setMobileOpen(false)} />

      <aside className="sidebar" aria-label="Main navigation">
        <div className="sidebar-brand">
          <BrandMark />
          <div className="brand-text">
            <span className="brand-name">FWMS</span>
            <span className="brand-sub">{ROLE_LABEL[user?.role] || 'Food waste'} workspace</span>
          </div>
        </div>
        <nav className="sidebar-nav">
          {sections.map((section) => (
            <div key={section.label}>
              <div className="sidebar-section-label">{section.label}</div>
              {section.items.map((item) => (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  title={collapsed ? item.label : undefined}
                  className={({ isActive }) => (isActive ? 'active' : '')}
                >
                  {item.icon && <item.icon size={18} />}
                  <span className="nav-label">{item.label}</span>
                  {item.key && <span className="nav-shortcut">G {item.key.toUpperCase()}</span>}
                </NavLink>
              ))}
            </div>
          ))}
        </nav>
        <div className="sidebar-footer">
          <div className="sidebar-user">
            <div className="avatar" title={user?.name}>{initials(user?.name)}</div>
            <div className="sidebar-user-meta">
              <span className="sidebar-user-name">{user?.name}</span>
              <span className="sidebar-user-role">{ROLE_LABEL[user?.role] || user?.role}</span>
            </div>
            <button className="icon-button" onClick={logout} aria-label="Log out" title="Log out">
              <LogOut size={17} />
            </button>
          </div>
          <button
            className="icon-button desktop-only"
            onClick={toggleCollapsed}
            aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
            title={collapsed ? 'Expand sidebar ( [ )' : 'Collapse sidebar ( [ )'}
            style={{ width: '100%', marginTop: 8 }}
          >
            {collapsed ? <ChevronsRight size={17} /> : <><ChevronsLeft size={17} /><span className="nav-label" style={{ fontSize: 12.5, flex: 'none' }}>Collapse</span></>}
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div className="topbar-left">
            <button className="icon-button mobile-only" onClick={() => setMobileOpen(true)} aria-label="Open navigation">
              <Menu size={20} />
            </button>
            <div className="topbar-title">
              {sectionLabel && <span className="topbar-crumb">{sectionLabel}</span>}
              <span className="topbar-page">{currentItem?.label || 'Dashboard'}</span>
            </div>
            {(showMessSelector || user?.messName || showDateRange) && <span className="topbar-divider" />}
            {showMessSelector && <MessSelector />}
            {!showMessSelector && user?.messName && (
              <span className="topbar-mess-name desktop-only"><Building2 size={14} />{user.messName}</span>
            )}
            {showDateRange && <DateRangePicker />}
          </div>
          <div className="topbar-user">
            <button className="search-trigger" onClick={() => setPaletteOpen(true)} aria-label="Open command palette">
              <Search size={15} />
              <span className="grow">Search or jump to…</span>
              <kbd>Ctrl K</kbd>
            </button>
            <button
              className="icon-button"
              onClick={toggleTheme}
              aria-label={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
              title={`${theme === 'dark' ? 'Light' : 'Dark'} mode (Shift+D)`}
            >
              {theme === 'dark' ? <Sun size={18} /> : <Moon size={18} />}
            </button>
            <NotificationsDropdown />
          </div>
        </header>

        {!online && (
          <div className="offline-banner">
            <WifiOff size={14} style={{ verticalAlign: -2, marginRight: 6 }} />
            You're offline — changes won't save until the connection is back.
          </div>
        )}

        <main className="content" ref={contentRef}>
          <Suspense fallback={<LoadingState label="Loading page…" />}>
            <Outlet />
          </Suspense>
        </main>
      </div>

      <button
        className={`back-to-top ${showTop ? 'visible' : ''}`}
        onClick={() => window.scrollTo({ top: 0, behavior: 'smooth' })}
        aria-label="Back to top"
      >
        <ArrowUp size={18} />
      </button>

      <CommandPalette
        open={paletteOpen}
        onClose={() => setPaletteOpen(false)}
        navItems={navItems}
        actions={QUICK_ACTIONS[user?.role] || []}
        commands={systemCommands}
      />

      <Modal open={shortcutsOpen} title="Keyboard shortcuts" onClose={() => setShortcutsOpen(false)} width={460}>
        <div className="shortcut-list">
          <div className="shortcut-row"><span>Command palette</span><span className="shortcut-keys"><kbd>Ctrl</kbd>+<kbd>K</kbd> or <kbd>/</kbd></span></div>
          <div className="shortcut-row"><span>Toggle dark mode</span><span className="shortcut-keys"><kbd>Shift</kbd>+<kbd>D</kbd></span></div>
          <div className="shortcut-row"><span>Collapse sidebar</span><span className="shortcut-keys"><kbd>[</kbd></span></div>
          <div className="shortcut-row"><span>This help</span><span className="shortcut-keys"><kbd>?</kbd></span></div>
          {navItems.filter((i) => i.key).map((i) => (
            <div className="shortcut-row" key={i.to}>
              <span>Go to {i.label}</span>
              <span className="shortcut-keys"><kbd>G</kbd> then <kbd>{i.key.toUpperCase()}</kbd></span>
            </div>
          ))}
        </div>
      </Modal>
    </div>
  )
}
