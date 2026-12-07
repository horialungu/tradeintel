import { useEffect, useState } from 'react'
import { Link, NavLink, Route, Routes } from 'react-router-dom'
import { getKey, setKey } from './api'
import Dashboard from './pages/Dashboard'
import Commodities from './pages/Commodities'
import CommodityDetails from './pages/CommodityDetails'
import GlobalTrade from './pages/GlobalTrade'
import MarketAnalysis from './pages/MarketAnalysis'
import Assistant from './pages/Assistant'
import Documents from './pages/Documents'
import { Logo } from './components/Logo'

export default function App() {
  const [key, setKeyState] = useState(getKey())
  // The key box is only needed when the gateway rejects a request (e.g. a build served without the dev proxy).
  const [needKey, setNeedKey] = useState(false)
  useEffect(() => {
    const show = () => setNeedKey(true)
    window.addEventListener('gti-unauthorized', show)
    return () => window.removeEventListener('gti-unauthorized', show)
  }, [])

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
            <NavLink to="/assistant">AI Assistant</NavLink>
            <NavLink to="/documents">Documents</NavLink>
          </nav>
          {needKey && (
            <input
              className="key" type="password" placeholder="API key" value={key}
              onChange={(e) => { setKeyState(e.target.value); setKey(e.target.value) }}
            />
          )}
        </div>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<Dashboard />} />
          <Route path="/commodities" element={<Commodities />} />
          <Route path="/commodities/:slug" element={<CommodityDetails />} />
          <Route path="/trade" element={<GlobalTrade />} />
          <Route path="/analysis" element={<MarketAnalysis />} />
          <Route path="/assistant" element={<Assistant />} />
          <Route path="/documents" element={<Documents />} />
        </Routes>
      </main>
      <footer className="bottom">
        <div>
          <span>Global Trade Intelligence · Spring Boot · Spring AI · MCP · Qdrant</span>
          <span>Answers are grounded in indexed documents and market-data tools</span>
        </div>
      </footer>
    </div>
  )
}