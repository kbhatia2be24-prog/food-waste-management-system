import axios from 'axios'

// In development this stays '/api' and the dev server proxies it to Spring Boot, so the browser
// makes same-origin calls. A deployed build has no such proxy: the API is on another host, so
// VITE_API_URL carries its full base (for example https://fwms-api.example.com/api) and is baked
// into the bundle at build time. Set it wherever the site is built, and add that site's origin to
// the backend's FRONTEND_ORIGIN, or the browser will refuse the responses.
const client = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api'
})

client.interceptors.request.use((config) => {
  const token = localStorage.getItem('fwms_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

client.interceptors.response.use(
  (response) => response,
  (error) => {
    if (error.response && error.response.status === 401) {
      localStorage.removeItem('fwms_token')
      localStorage.removeItem('fwms_user')
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }
    return Promise.reject(error)
  }
)

export function apiErrorMessage(error) {
  if (error.response && error.response.data && error.response.data.message) {
    return error.response.data.message
  }
  return 'Something went wrong. Please try again.'
}

export default client
