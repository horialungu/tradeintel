import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { api, getToken, setToken, type Me } from './api'

interface AuthState {
  user: Me | null
  loading: boolean
  login: (username: string, password: string) => Promise<void>
  register: (username: string, password: string) => Promise<void>
  logout: () => void
}

const Ctx = createContext<AuthState | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<Me | null>(null)
  const [loading, setLoading] = useState(!!getToken())

  const logout = useCallback(() => { setToken(null); setUser(null) }, [])

  // Restore the session of this tab, if there is a token and it is still valid.
  useEffect(() => {
    if (!getToken()) return
    api.me().then(setUser).catch(() => setToken(null)).finally(() => setLoading(false))
  }, [])

  // Any 401 from the API (expired token) sends the user back to the login page.
  useEffect(() => {
    window.addEventListener('gti-unauthorized', logout)
    return () => window.removeEventListener('gti-unauthorized', logout)
  }, [logout])

  const value = useMemo<AuthState>(() => ({
    user, loading, logout,
    login: async (username, password) => {
      const s = await api.login(username, password)
      setToken(s.token)
      setUser({ username: s.username, role: s.role })
    },
    register: async (username, password) => {
      await api.register(username, password)
      const s = await api.login(username, password)
      setToken(s.token)
      setUser({ username: s.username, role: s.role })
    },
  }), [user, loading, logout])

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useAuth(): AuthState {
  const v = useContext(Ctx)
  if (!v) throw new Error('useAuth must be used inside AuthProvider')
  return v
}