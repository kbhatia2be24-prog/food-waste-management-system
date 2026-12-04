import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

// The single shared .env lives at the repository root and feeds all three services.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, '..', '')
  // Requests go to /api on the dev server and are proxied to Spring Boot, so the browser makes
  // same-origin calls and CORS never enters the picture during development.
  const target = env.VITE_API_BASE_URL || 'http://127.0.0.1:8080'

  // The browser still attaches an Origin header to the proxied request, and Spring's CORS filter
  // would then judge it against the one allowed origin and answer 403 the moment the dev server
  // runs on any other port. Dropping the header is what makes the call genuinely same-origin, so
  // development works on whatever port is free. Production is unaffected: the browser talks to
  // the real origin there, and the CORS configuration is what guards it.
  const sameOrigin = {
    target,
    changeOrigin: true,
    configure: (proxy) => {
      proxy.on('proxyReq', (proxyReq) => {
        proxyReq.removeHeader('origin')
        proxyReq.removeHeader('referer')
      })
    }
  }

  return {
    plugins: [react()],
    envDir: '..',
    server: {
      port: 5173,
      // Not strict: if 5173 is busy, moving to the next free port is better than refusing to
      // start, and the proxy above means the port no longer has to match anything.
      strictPort: false,
      proxy: { '/api': sameOrigin }
    },
    preview: {
      port: 5173,
      strictPort: false,
      proxy: { '/api': sameOrigin }
    }
  }
})
