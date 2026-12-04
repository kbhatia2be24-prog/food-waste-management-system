import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import {
  ArrowRight, BrainCircuit, Eye, EyeOff, HeartHandshake, Lock, Mail, Moon, Recycle, ShieldCheck,
  Sun, ChefHat, GraduationCap, AlertTriangle, Leaf, Utensils, CloudSun
} from 'lucide-react'
import { useAuth } from '../context/AuthContext.jsx'
import { useTheme } from '../context/ThemeContext.jsx'
import { apiErrorMessage } from '../api/client.js'
import BrandMark from '../components/BrandMark.jsx'
import { gsap, prefersReducedMotion } from '../lib/motion.jsx'

const HOME_BY_ROLE = {
  ADMIN: '/admin',
  MESS_MANAGER: '/manager',
  STUDENT: '/student'
}

const DEMO_ACCOUNTS = [
  { label: 'Admin', email: 'admin@fwms.local', password: 'Admin@123', icon: ShieldCheck, tone: 'violet' },
  { label: 'Manager A', email: 'manager.a@fwms.local', password: 'Manager@123', icon: ChefHat, tone: 'accent' },
  { label: 'Manager B', email: 'manager.b@fwms.local', password: 'Manager@123', icon: ChefHat, tone: 'sky' },
  { label: 'Student', email: 'student.a1@fwms.local', password: 'Student@123', icon: GraduationCap, tone: 'amber' }
]

const FEATURES = [
  { icon: BrainCircuit, title: 'Predict', text: 'ML forecasts attendance for every meal' },
  { icon: Recycle, title: 'Reduce', text: 'Cook what will be eaten, not more' },
  { icon: HeartHandshake, title: 'Donate', text: 'Route surplus to NGOs in minutes' }
]

// Decorative orbit: three rings of food/eco icons slowly rotating around a glowing core.
function Orbit({ innerRef }) {
  const ring = (r, icons, cls) => (
    <g className={cls}>
      <circle cx="210" cy="210" r={r} fill="none" stroke="rgba(167,243,208,0.18)" strokeDasharray="3 7" />
      {icons.map((Icon, i) => {
        const a = (i / icons.length) * Math.PI * 2
        const x = 210 + r * Math.cos(a)
        const y = 210 + r * Math.sin(a)
        return (
          <g key={i} transform={`translate(${x - 17} ${y - 17})`}>
            <rect width="34" height="34" rx="11" fill="rgba(6,78,59,0.85)" stroke="rgba(110,231,183,0.35)" />
            <g transform="translate(8 8)" color="#6EE7B7"><Icon size={18} /></g>
          </g>
        )
      })}
    </g>
  )
  return (
    <svg ref={innerRef} className="login-orbit" viewBox="0 0 420 420" aria-hidden="true">
      <defs>
        <radialGradient id="core" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stopColor="#6EE7B7" stopOpacity="0.9" />
          <stop offset="60%" stopColor="#10B981" stopOpacity="0.25" />
          <stop offset="100%" stopColor="#10B981" stopOpacity="0" />
        </radialGradient>
      </defs>
      <circle className="orbit-core" cx="210" cy="210" r="70" fill="url(#core)" />
      {ring(95, [Leaf, Utensils], 'orbit-r1')}
      {ring(145, [ChefHat, Recycle, CloudSun], 'orbit-r2')}
      {ring(195, [HeartHandshake, BrainCircuit, Leaf, Utensils], 'orbit-r3')}
    </svg>
  )
}

export default function Login() {
  const { login } = useAuth()
  const { theme, toggleTheme } = useTheme()
  const navigate = useNavigate()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [capsOn, setCapsOn] = useState(false)
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)

  const heroRef = useRef(null)
  const cardRef = useRef(null)
  const orbitRef = useRef(null)

  useEffect(() => {
    document.title = 'Sign in · FWMS'
    if (prefersReducedMotion()) return undefined
    const ctx = gsap.context(() => {
      const tl = gsap.timeline({ defaults: { ease: 'power4.out' } })
      tl.from('.login-brand', { y: -20, autoAlpha: 0, duration: 0.7 })
        .from('.login-headline .line > span', { yPercent: 110, duration: 1.1, stagger: 0.12 }, '-=0.3')
        .from('.login-lede', { y: 18, autoAlpha: 0, duration: 0.8 }, '-=0.7')
        .from('.login-feature', { y: 30, autoAlpha: 0, duration: 0.8, stagger: 0.1 }, '-=0.6')
        .from('.login-orbit', { scale: 0.6, autoAlpha: 0, rotate: -40, duration: 1.6, ease: 'expo.out' }, 0.2)
        .from('.login-card', { y: 40, autoAlpha: 0, duration: 1, ease: 'expo.out' }, 0.15)
        .from('.login-card .stagger-in', { y: 14, autoAlpha: 0, duration: 0.6, stagger: 0.06 }, 0.45)

      gsap.to('.orbit-r1', { rotate: 360, duration: 40, repeat: -1, ease: 'none', svgOrigin: '210 210' })
      gsap.to('.orbit-r2', { rotate: -360, duration: 60, repeat: -1, ease: 'none', svgOrigin: '210 210' })
      gsap.to('.orbit-r3', { rotate: 360, duration: 90, repeat: -1, ease: 'none', svgOrigin: '210 210' })
      gsap.to('.orbit-core', { scale: 1.15, duration: 2.4, yoyo: true, repeat: -1, ease: 'sine.inOut', svgOrigin: '210 210' })
      gsap.utils.toArray('.login-blob').forEach((blob, i) => {
        gsap.to(blob, {
          x: gsap.utils.random(-80, 80), y: gsap.utils.random(-60, 60), scale: gsap.utils.random(0.85, 1.25),
          duration: 7 + i * 2, yoyo: true, repeat: -1, ease: 'sine.inOut'
        })
      })
    }, heroRef.current?.parentElement || undefined)

    // Mouse parallax on the orbit and blobs.
    const hero = heroRef.current
    const xTo = gsap.quickTo(orbitRef.current, 'x', { duration: 0.9, ease: 'power3.out' })
    const yTo = gsap.quickTo(orbitRef.current, 'y', { duration: 0.9, ease: 'power3.out' })
    function onMove(e) {
      const r = hero.getBoundingClientRect()
      const dx = (e.clientX - r.left) / r.width - 0.5
      const dy = (e.clientY - r.top) / r.height - 0.5
      xTo(dx * -40)
      yTo(dy * -40)
    }
    hero?.addEventListener('mousemove', onMove)
    return () => {
      hero?.removeEventListener('mousemove', onMove)
      ctx.revert()
    }
  }, [])

  function shake() {
    if (prefersReducedMotion() || !cardRef.current) return
    gsap.fromTo(cardRef.current, { x: 0 }, { keyframes: { x: [-10, 10, -7, 7, -3, 0] }, duration: 0.5, ease: 'power2.out' })
  }

  async function doLogin(loginEmail, loginPassword) {
    setError('')
    if (!loginEmail || !loginPassword) {
      setError('Enter both email and password.')
      shake()
      return
    }
    setSubmitting(true)
    try {
      const user = await login(loginEmail, loginPassword)
      if (!prefersReducedMotion() && cardRef.current) {
        await gsap.to(cardRef.current, { scale: 0.96, autoAlpha: 0, y: -10, duration: 0.35, ease: 'power2.in' })
      }
      navigate(HOME_BY_ROLE[user.role] || '/login')
    } catch (err) {
      setError(apiErrorMessage(err))
      shake()
    } finally {
      setSubmitting(false)
    }
  }

  function handleSubmit(e) {
    e.preventDefault()
    doLogin(email, password)
  }

  function signInAsDemo(account) {
    setEmail(account.email)
    setPassword(account.password)
    doLogin(account.email, account.password)
  }

  function onPasswordKey(e) {
    if (typeof e.getModifierState === 'function') setCapsOn(e.getModifierState('CapsLock'))
  }

  return (
    <div className="login-page">
      <section className="login-hero" ref={heroRef}>
        <div className="login-blob" style={{ width: 380, height: 380, background: '#10B981', top: '-80px', right: '10%' }} />
        <div className="login-blob" style={{ width: 300, height: 300, background: '#0EA5E9', bottom: '-60px', left: '-40px', opacity: 0.35 }} />
        <div className="login-blob" style={{ width: 220, height: 220, background: '#F59E0B', top: '45%', left: '40%', opacity: 0.18 }} />
        <Orbit innerRef={orbitRef} />

        <div className="login-brand">
          <BrandMark size={40} />
          FWMS
        </div>

        <div>
          <h1 className="login-headline">
            <span className="line"><span>Cook smarter.</span></span>
            <span className="line"><span>Waste <span className="grad">less.</span></span></span>
            <span className="line"><span>Feed more.</span></span>
          </h1>
          <p className="login-lede">
            The food-waste platform for campus messes — attendance forecasts, live waste tracking,
            and a direct line to NGOs for every surplus kilo.
          </p>
          <div className="login-features">
            {FEATURES.map((f) => (
              <div className="login-feature" key={f.title}>
                <f.icon size={22} />
                <strong>{f.title}</strong>
                <span>{f.text}</span>
              </div>
            ))}
          </div>
        </div>

        <div className="login-foot">Food Waste Management System · Built for hostels &amp; campus dining</div>
      </section>

      <section className="login-form-side">
        <button
          className="icon-button login-theme-toggle"
          onClick={toggleTheme}
          aria-label={theme === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}
        >
          {theme === 'dark' ? <Sun size={19} /> : <Moon size={19} />}
        </button>

        <div className="login-card" ref={cardRef}>
          <h1 className="stagger-in">Welcome back</h1>
          <p className="login-subtitle stagger-in">Sign in to your FWMS workspace.</p>

          <form onSubmit={handleSubmit} noValidate>
            <div className="field stagger-in">
              <label htmlFor="login-email">Email</label>
              <div className="input-icon">
                <Mail size={17} />
                <input
                  id="login-email"
                  type="email"
                  autoComplete="username"
                  placeholder="you@college.edu"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  autoFocus
                  style={{ width: '100%' }}
                />
              </div>
            </div>
            <div className="field stagger-in">
              <label htmlFor="login-password">Password</label>
              <div className="input-icon">
                <Lock size={17} />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  placeholder="Enter your password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  onKeyUp={onPasswordKey}
                  onKeyDown={onPasswordKey}
                  style={{ width: '100%', paddingRight: 44 }}
                />
                <span className="input-trailing">
                  <button
                    type="button"
                    className="icon-button"
                    onClick={() => setShowPassword((v) => !v)}
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                  >
                    {showPassword ? <EyeOff size={17} /> : <Eye size={17} />}
                  </button>
                </span>
              </div>
              {capsOn && <div className="caps-warning"><AlertTriangle size={13} /> Caps Lock is on</div>}
            </div>

            {error && <div className="error-box" role="alert"><AlertTriangle size={16} style={{ flexShrink: 0, marginTop: 1 }} />{error}</div>}

            <button type="submit" className="primary login-submit stagger-in" disabled={submitting}>
              {submitting ? <><span className="spinner" style={{ borderColor: 'rgba(255,255,255,0.35)', borderTopColor: 'currentColor' }} /> Signing in…</> : <>Sign in <ArrowRight size={17} /></>}
            </button>
          </form>

          <div className="login-divider stagger-in">One-click demo sign-in</div>
          <div className="demo-grid stagger-in">
            {DEMO_ACCOUNTS.map((a) => (
              <button key={a.email} type="button" className={`demo-chip tone-${a.tone}`} onClick={() => signInAsDemo(a)} disabled={submitting}>
                <span className="demo-icon" style={{ background: 'var(--kpi-tint)', color: 'var(--kpi-color)' }}><a.icon size={16} /></span>
                <span className="demo-text">
                  <strong>{a.label}</strong>
                  <span>{a.email}</span>
                </span>
              </button>
            ))}
          </div>
        </div>
      </section>
    </div>
  )
}
