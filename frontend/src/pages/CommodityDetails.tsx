import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { Area, AreaChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api } from '../api'
import { useLoad } from '../components/useLoad'
import { fmt, PageHead, Status } from '../components/Status'

export default function CommodityDetails() {
  const { slug = '' } = useParams()
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const info = useLoad(() => api.commodity(slug), [slug])
  const prices = useLoad(() => api.prices(slug, from || undefined, to || undefined), [slug, from, to])
  const trade = useLoad(() => api.trade(slug), [slug])
  const s = prices.data
  const values = (s?.points ?? []).map((p) => p.price).filter((p): p is number => p !== null)
  const first = values[0]
  const last = values[values.length - 1]
  const change = first && last !== undefined ? ((last - first) / first) * 100 : null
  return (
    <>
      <div className="crumbs"><Link to="/commodities">Commodities</Link> / {info.data?.name ?? slug}</div>
      <PageHead title={info.data?.name ?? slug} subtitle={info.data ? `${info.data.description} (${info.data.category}, HS ${info.data.hsCode})` : undefined} />
      <Status loading={info.loading} error={info.error} />

      <div className="row">
        <label>From <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} /></label>
        <label>To <input type="date" value={to} onChange={(e) => setTo(e.target.value)} /></label>
        {(from || to) && <button className="secondary" onClick={() => { setFrom(''); setTo('') }}>Reset</button>}
      </div>
      <Status loading={prices.loading} error={prices.error} />
      {s && (
        <>
          <div className="stats">
            <div className="kpi"><div className="label">Latest</div><div className="value">{fmt(last)}</div><div className="sub">{s.currency} per {s.unit}</div></div>
            <div className="kpi"><div className="label">Change over period</div><div className={`value ${change === null ? '' : change >= 0 ? 'up' : 'down'}`}>{change === null ? '—' : `${change >= 0 ? '+' : ''}${fmt(change)}%`}</div><div className="sub">first to last observation</div></div>
            <div className="kpi"><div className="label">Range</div><div className="value" style={{ fontSize: '1.15rem', marginTop: '.45rem' }}>{values.length ? `${fmt(Math.min(...values), 0)} – ${fmt(Math.max(...values), 0)}` : '—'}</div><div className="sub">min – max</div></div>
            <div className="kpi"><div className="label">Observations</div><div className="value">{s.observations}</div><div className="sub">{s.frequency} · {s.missing} missing</div></div>
          </div>
          <div className="chart">
            <ResponsiveContainer width="100%" height={330}>
              <AreaChart data={s.points} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
                <defs>
                  <linearGradient id="fill" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="0%" stopColor="#2f5bea" stopOpacity={0.25} />
                    <stop offset="100%" stopColor="#2f5bea" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#e8edf5" vertical={false} />
                <XAxis dataKey="date" minTickGap={48} tick={{ fill: '#8492a6', fontSize: 12 }} axisLine={false} tickLine={false} />
                <YAxis domain={['auto', 'auto']} tick={{ fill: '#8492a6', fontSize: 12 }} axisLine={false} tickLine={false} width={56} />
                <Tooltip formatter={(v: number) => [`${fmt(v)} ${s.currency}`, 'Price']} contentStyle={{ borderRadius: 10, border: '1px solid #e3e8f0' }} />
                <Area type="monotone" dataKey="price" stroke="#2f5bea" strokeWidth={2} fill="url(#fill)" connectNulls={false} />
              </AreaChart>
            </ResponsiveContainer>
          </div>
          <p className="muted">Source {s.source}. Missing observations are shown as gaps, never as zero.</p>
        </>
      )}

      <h3>Largest trade flows</h3>
      <Status loading={trade.loading} error={trade.error} />
      {trade.data && (
        <div className="table-wrap">
          <table>
            <thead><tr><th>Reporter</th><th>Partner</th><th>Year</th><th>Flow</th><th className="num">Value (USD)</th><th>Source</th></tr></thead>
            <tbody>
              {trade.data.flows.slice(0, 8).map((r, i) => (
                <tr key={i}><td>{r.reporter}</td><td>{r.partner}</td><td>{r.year}</td>
                  <td><span className={`badge ${r.flow.toLowerCase()}`}>{r.flow}</span></td>
                  <td className="num">{fmt(r.tradeValueUsd, 0)}</td><td>{r.source}</td></tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}