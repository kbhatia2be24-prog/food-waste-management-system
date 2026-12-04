import { createContext, useContext, useState, useCallback } from 'react'
import client from '../api/client.js'

const AuthContext = createContext(null)

function toStoredUser(profile) {
  return {
    userId: profile.id,
    name: profile.fullName,
    email: profile.email,
    role: profile.role,
    messId: profile.messId,
    messName: profile.messName,
    student: profile.student ?? null
  }
}

function loadStoredUser() {
  try {
    const raw = localStorage.getItem('fwms_user')
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(loadStoredUser())

  // The API returns { token, expiresAt, user: {...} }; the pages read a flatter shape than that,
  // so the profile is mapped once here rather than in every page.
  const login = useCallback(async (email, password) => {
    const response = await client.post('/auth/login', { email, password })
    const { token, user: profile } = response.data
    localStorage.setItem('fwms_token', token)
    const storedUser = toStoredUser(profile)
    localStorage.setItem('fwms_user', JSON.stringify(storedUser))
    setUser(storedUser)
    return storedUser
  }, [])

  const logout = useCallback(() => {
    localStorage.removeItem('fwms_token')
    localStorage.removeItem('fwms_user')
    setUser(null)
  }, [])

  return (
    <AuthContext.Provider value={{ user, login, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
