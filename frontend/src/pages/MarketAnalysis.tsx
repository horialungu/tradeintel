import { useState } from 'react'
import { CartesianGrid, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { api, type PriceSeries } from '../api'
import { useLoad } from '../components/useLoad'
import { fmt, PageHead, Status } from '../components/Status'

/** Rebases both series to 100 at their first observation so different units can share one axis. */
function rebased(a: PriceSeries, b: PriceSeries) {
  const base = (s: PriceSeries) => s.points.find((p) => p.price !== null)?.price ?? null
  const ba = base(a), bb = base(b)
  const byDate = new Map<string, Record<string, number | string | null>>()
  const add = (s: PriceSeries, b0: number | null) => s.points.forEach((p) => {
    const row = byDate.get(p.date) ?? { date: p.date }
    row[s.commodity] = p.price !== null && b0 ? (p.price / b0) * 100 : null
    byDate.set(p.date, row)
  })
  add(a, ba); add(b, bb)
  return [...byDate.values()].sort((x, y) => String(x.date).localeCompare(String(y.date)))
}

export default function MarketAnalysis() {
  const list = useLoad(() => api.commodities(), [])
  const [a, setA] = useState('gold')
  const [b, setB] = useState('silver')
  const cmp = useLoad(() => api.compare(a, b), [a, b])
  const sa = useLoad(() => api.prices(a), [a])
  const sb = useLoad(() => api.prices(b), [b])
  const options = (list.data ?? []).map((c) => <option key={c.slug} value={c.slug}>{c.name}</option>)
  return (
    <>
      <PageHead title="Market Analysis" subtitle="Compare two commodities. Series with different units are rebased to 100 at the first observation." />
      <div className="row">
        <label>Commodity A <select value={a} onChange={(e) => setA(e.target.value)}>{options}</select></label>
        <label>Commodity B <select value={b} onChange={(e) => setB(e.target.value)}>{options}</select></label>
      </div>
      <Status loading={cmp.loading} error={cmp.error} />
      {cmp.data && (
        <>
          {cmp.data.warnings.map((w, i) => <div key={i} className="alert warn">{w}</div>)}
          <div className="cards">
            {[cmp.data.a, cmp.data.b].map((s, i) => (
              <div className="card" key={s.commodity} style={{ ['--cat' as string]: i === 0 ? '#2f5bea' : '#dc2626' }}>
                <strong style={{ textTransform: 'capitalize' }}>{s.commodity.replace('-', ' ')}</strong>
                <span className="desc">Average {fmt(s.average)} {s.currency}/{s.unit}</span>
                <span className="desc">Min {fmt(s.min)} · Max {fmt(s.max)}</span>
                <span className="chips">
                  <span className="chip">{s.changePercent === null ? '—' : `${s.changePercent >= 0 ? '+' : ''}${fmt(s.changePercent)}%`} change</span>
                  <span className="chip">{s.observations} observations</span>
                </span>
              </div>
            ))}
          </div>
        </>
      )}
      {sa.data && sb.data && (
        <>
          <h3>Rebased comparison (first observation = 100)</h3>
          <div className="chart">
            <ResponsiveContainer width="100%" height={340}>
              <LineChart data={rebased(sa.data, sb.data)} margin={{ top: 10, right: 16, left: 0, bottom: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e8edf5" vertical={false} />
                <XAxis dataKey="date" minTickGap={48} tick={{ fill: '#8492a6', fontSize: 12 }} axisLine={false} tickLine={false} />
                <YAxis domain={['auto', 'auto']} tick={{ fill: '#8492a6', fontSize: 12 }} axisLine={false} tickLine={false} width={44} />
                <Tooltip formatter={(v: number) => fmt(v, 1)} contentStyle={{ borderRadius: 10, border: '1px solid #e3e8f0' }} />
                <Legend />
                <Line type="monotone" dataKey={sa.data.commodity} stroke="#2f5bea" strokeWidth={2} dot={false} />
                <Line type="monotone" dataKey={sb.data.commodity} stroke="#dc2626" strokeWidth={2} dot={false} />
              </LineChart>
            </ResponsiveContainer>
          </div>
        </>
      )}
    </>
  )
}