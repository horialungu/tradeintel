import { Link, Navigate, NavLink, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth'
import { Logo } from './components/Logo'
import { SHOW_EXTRAS } from './features'
import Search from './pages/Search'
import Assistant from './pages/Assistant'
import Commodities from './pages/Commodities'
import CommodityDetails from './pages/CommodityDetails'
import Dashboard from './pages/Dashboard'
import Documents from './pages/Documents'
import GlobalTrade from './pages/GlobalTrade'
import Login from './pages/Login'
import MarketAnalysis from './pages/MarketAnalysis'

export default function App() {
  const { user, loading, logout } = useAuth()

  if (loading) return <div className="auth-page"><div className="loading"><span className="spinner" />Loading…</div></div>
  if (!user) return <Login />

  return (
    <div className="app">
      <header className="top">
        <div className="top-inner">
          <Link to="/" className="brand">
            <Logo />
            <span className="brand-text">
              <strong>Global Trade Intelligence</strong>
            </span>
          </Link>
          <nav className="main">
            <NavLink to="/" end>Dashboard</NavLink>
            <NavLink to="/commodities">Commodities</NavLink>
            <NavLink to="/trade">Global Trade</NavLink>
            <NavLink to="/analysis">Market Analysis</NavLink>
            <NavLink to="/search">Document Search</NavLink>
            {SHOW_EXTRAS && <NavLink to="/assistant">AI Assistant</NavLink>}
            <NavLink to="/documents">Documents</NavLink>
          </nav>
          <div className="user-chip">
            <span className="avatar-sm">{user.username.slice(0, 1).toUpperCase()}</span>
            <span className="who">
              <strong>{user.username}</strong>
            </span>
            <button className="ghost" onClick={logout}>Sign out</button>
          </div>
        </div>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<Dashboard />} />
          <Route path="/commodities" element={<Commodities />} />
          <Route path="/commodities/:slug" element={<CommodityDetails />} />
          <Route path="/trade" element={<GlobalTrade />} />
          <Route path="/analysis" element={<MarketAnalysis />} />
          <Route path="/search" element={<Search />} />
          {SHOW_EXTRAS && <Route path="/assistant" element={<Assistant />} />}
          <Route path="*" element={<Navigate to="/" replace />} />
          <Route path="/documents" element={<Documents />} />
        </Routes>
      </main>
      <footer className="bottom">
        <div>
          <span>{SHOW_EXTRAS ? 'Global Trade Intelligence · Spring Boot · Spring AI · MCP · Qdrant' : 'Global Trade Intelligence · Spring Boot · Spring AI · Qdrant'}</span>
          <span>{SHOW_EXTRAS ? 'Answers are grounded in indexed documents and market-data tools' : 'Search results are grounded in the indexed documents'}</span>
        </div>
      </footer>
    </div>
  )
}