import { useState } from 'react'
import { useAuth } from '../auth'
import { Logo } from '../components/Logo'

export default function Login() {
  const { login, register } = useAuth()
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: React.FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      if (mode === 'login') await login(username, password)
      else await register(username, password)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="auth-page">
      <form className="auth-card" onSubmit={submit}>
        <div className="auth-logo"><Logo size={52} /></div>
        <h2>{mode === 'login' ? 'Sign in' : 'Create your account'}</h2>
        <p className="muted">Global Trade Intelligence</p>
        <label>Username
          <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" autoFocus
                 placeholder="e.g. alice" maxLength={32} />
        </label>
        <label>Password
          <input type="password" value={password} onChange={(e) => setPassword(e.target.value)}
                 autoComplete={mode === 'login' ? 'current-password' : 'new-password'}
                 placeholder={mode === 'register' ? 'At least 8 characters' : 'Your password'} />
        </label>
        {error && <div className="alert error" style={{ margin: 0 }}>{error}</div>}
        <button disabled={busy || !username || !password}>
          {busy ? 'Please wait…' : mode === 'login' ? 'Sign in' : 'Create account'}
        </button>
        <div className="auth-switch">
          {mode === 'login' ? (
            <>No account yet? <a href="#" onClick={(e) => { e.preventDefault(); setMode('register'); setError(null) }}>Create one</a></>
          ) : (
            <>Already registered? <a href="#" onClick={(e) => { e.preventDefault(); setMode('login'); setError(null) }}>Sign in</a></>
          )}
        </div>
      </form>
    </div>
  )
}