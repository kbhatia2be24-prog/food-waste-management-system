import { useEffect, useRef } from 'react'
import gsap from 'gsap'
import { ScrollTrigger } from 'gsap/ScrollTrigger'

gsap.registerPlugin(ScrollTrigger)

export { gsap, ScrollTrigger }

export function prefersReducedMotion() {
  return typeof window !== 'undefined' && window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
}

// Every surface the pages render. Anything matching this inside the content area
// fades/slides in the first time it scrolls into view — no per-page code needed.
const REVEAL_SELECTOR = [
  '.hero',
  '.page-head',
  '.content h1',
  '.page-subtitle',
  '.tabs',
  '.panel',
  '.chart-panel',
  '.impact-panel',
  '.kpi',
  '.timeline-card',
  '.planner-day-head',
  '.planner-cell',
  '.planner-mobile-day',
  '.planner-toolbar',
  '[data-reveal]'
].join(',')

const EXCLUDE = '.drawer, .modal, .cmdk, .dropdown-panel, .notif-dropdown'

function hasRevealAncestor(node, root) {
  let parent = node.parentElement
  while (parent && parent !== root) {
    if (parent.matches(REVEAL_SELECTOR)) return true
    parent = parent.parentElement
  }
  return false
}

/**
 * Watches a container and reveals new content with a ScrollTrigger batch.
 * Works with async data: when a page swaps its loading state for real content,
 * the MutationObserver sees the new nodes and animates them as they enter the viewport.
 */
export function useAutoReveal(containerRef) {
  useEffect(() => {
    const root = containerRef.current
    if (!root || prefersReducedMotion()) return undefined

    let frame = null
    let refreshTimer = null
    const triggers = []
    const safetyTimers = []

    const reveal = (targets) =>
      gsap.to(targets, {
        autoAlpha: 1,
        y: 0,
        scale: 1,
        duration: 0.75,
        ease: 'power3.out',
        stagger: 0.06,
        overwrite: true,
        clearProps: 'opacity,visibility,transform'
      })

    const scan = () => {
      frame = null
      const nodes = Array.from(root.querySelectorAll(REVEAL_SELECTOR)).filter(
        (n) => !n.dataset.revealed && !n.closest(EXCLUDE) && !hasRevealAncestor(n, root)
      )
      if (nodes.length === 0) return
      nodes.forEach((n) => { n.dataset.revealed = '1' })
      gsap.set(nodes, { autoAlpha: 0, y: 26, scale: 0.985 })
      triggers.push(
        ...ScrollTrigger.batch(nodes, {
          start: 'top 95%',
          once: true,
          onEnter: (batch) => reveal(batch)
        })
      )
      // Safety net: never leave something visible-but-hidden (e.g. layout shifted before refresh).
      safetyTimers.push(
        setTimeout(() => {
          const stuck = nodes.filter(
            (n) => n.isConnected && getComputedStyle(n).visibility === 'hidden' && n.getBoundingClientRect().top < window.innerHeight
          )
          if (stuck.length) reveal(stuck)
        }, 1800)
      )
    }

    const schedule = () => {
      if (!frame) frame = requestAnimationFrame(scan)
    }

    const scheduleRefresh = () => {
      clearTimeout(refreshTimer)
      refreshTimer = setTimeout(() => ScrollTrigger.refresh(), 120)
    }

    scan()
    const mutationObserver = new MutationObserver(schedule)
    mutationObserver.observe(root, { childList: true, subtree: true })
    const resizeObserver = new ResizeObserver(scheduleRefresh)
    resizeObserver.observe(root)

    return () => {
      mutationObserver.disconnect()
      resizeObserver.disconnect()
      if (frame) cancelAnimationFrame(frame)
      clearTimeout(refreshTimer)
      safetyTimers.forEach(clearTimeout)
      triggers.forEach((t) => t.kill())
    }
  }, [containerRef])
}

/** Thin progress bar scrubbed to window scroll. */
export function useScrollProgress(barRef) {
  useEffect(() => {
    const el = barRef.current
    if (!el) return undefined
    const tween = gsap.to(el, {
      scaleX: 1,
      ease: 'none',
      scrollTrigger: { start: 0, end: 'max', scrub: 0.3 }
    })
    return () => {
      tween.scrollTrigger?.kill()
      tween.kill()
    }
  }, [barRef])
}

/** Count-up number that re-tweens from the previous value whenever `value` changes. */
export function AnimatedNumber({ value, format = (n) => String(n), duration = 1.3 }) {
  const ref = useRef(null)
  const previous = useRef(0)

  useEffect(() => {
    const el = ref.current
    if (!el) return undefined
    const target = Number(value)
    if (value === null || value === undefined || Number.isNaN(target) || prefersReducedMotion()) {
      el.textContent = format(value)
      if (!Number.isNaN(target)) previous.current = target
      return undefined
    }
    const state = { v: previous.current }
    const tween = gsap.to(state, {
      v: target,
      duration,
      ease: 'power3.out',
      onUpdate: () => { el.textContent = format(state.v) },
      onComplete: () => { el.textContent = format(target) }
    })
    previous.current = target
    return () => tween.kill()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [value])

  const initial = value === null || value === undefined || Number.isNaN(Number(value)) ? format(value) : format(0)
  return <span ref={ref}>{initial}</span>
}

/** Small press/ripple feedback for any element via GSAP. */
export function pulse(el) {
  if (!el || prefersReducedMotion()) return
  gsap.fromTo(el, { scale: 0.94 }, { scale: 1, duration: 0.5, ease: 'elastic.out(1, 0.45)' })
}
