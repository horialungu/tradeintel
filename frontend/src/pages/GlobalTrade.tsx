import { useState } from 'react'
import { api } from '../api'
import { useLoad } from '../components/useLoad'
import { fmt, PageHead, Status } from '../components/Status'

export default function GlobalTrade() {
  const list = useLoad(() => api.commodities(), [])
  const [slug, setSlug] = useState('copper')
  const [year, setYear] = useState('')
  const [flow, setFlow] = useState('')
  const trade = useLoad(() => api.trade(slug, year || undefined, flow || undefined), [slug, year, flow])
  const t = trade.data
  return (
    <>
      <PageHead title="Global Trade" subtitle="Import and export flows by reporting country, partner and year." />
      <div className="row">
        <label>Commodity
          <select value={slug} onChange={(e) => setSlug(e.target.value)}>
            {(list.data ?? []).map((c) => <option key={c.slug} value={c.slug}>{c.name}</option>)}
          </select>
        </label>
        <label>Year
          <select value={year} onChange={(e) => setYear(e.target.value)}>
            <option value="">All years</option><option>2021</option><option>2022</option><option>2023</option>
          </select>
        </label>
        <label>Flow
          <select value={flow} onChange={(e) => setFlow(e.target.value)}>
            <option value="">Import and export</option><option>Import</option><option>Export</option>
          </select>
        </label>
      </div>
      <Status loading={trade.loading} error={trade.error} />
      {t && (
        <>
          <div className="stats">
            <div className="kpi"><div className="label">Total value</div><div className="value">{fmt(t.totalValueUsd / 1e6, 0)}M</div><div className="sub">USD, reporter-declared</div></div>
            <div className="kpi"><div className="label">Records</div><div className="value">{t.rows}</div><div className="sub">matching the filters</div></div>
            <div className="kpi"><div className="label">HS heading</div><div className="value">{t.hsCode}</div><div className="sub">customs classification</div></div>
          </div>
          <div className="table-wrap">
            <table>
              <thead><tr><th>Reporter</th><th>Partner</th><th>Year</th><th>Flow</th><th className="num">Value (USD)</th><th className="num">Net weight (kg)</th><th>HS</th></tr></thead>
              <tbody>
                {t.flows.map((r, i) => (
                  <tr key={i}><td>{r.reporter}</td><td>{r.partner}</td><td>{r.year}</td>
                    <td><span className={`badge ${r.flow.toLowerCase()}`}>{r.flow}</span></td>
                    <td className="num">{fmt(r.tradeValueUsd, 0)}</td><td className="num">{fmt(r.netWeightKg, 0)}</td><td>{r.hsCode}</td></tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </>
  )
}