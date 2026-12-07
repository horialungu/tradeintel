import { Link } from 'react-router-dom'
import { api, type Commodity } from '../api'
import { useLoad } from '../components/useLoad'
import { SHOW_EXTRAS } from '../features'
import { PageHead, Status } from '../components/Status'

export default function Dashboard() {
  const list = useLoad(() => api.commodities(), [])
  const docs = useLoad(() => api.documents(), [])
  const data = list.data ?? []
  const byCategory = data.reduce<Record<string, Commodity[]>>((acc, c) => {
    ;(acc[c.category] ??= []).push(c)
    return acc
  }, {})
  return (
    <>
      <PageHead title="Dashboard" subtitle={SHOW_EXTRAS ? 'Ten strategic commodities: price history, trade flows and an AI assistant that cites its sources.' : 'Ten strategic commodities: price history, trade flows and a searchable library of documents with cited sources.'} />
      <div className="kpis">
        <div className="kpi"><div className="label">Commodities tracked</div><div className="value">{data.length || '—'}</div><div className="sub">across {Object.keys(byCategory).length} categories</div></div>
        <div className="kpi"><div className="label">Indexed documents</div><div className="value">{docs.data ? docs.data.length : '—'}</div><div className="sub">searchable with citations</div></div>
        {SHOW_EXTRAS && <div className="kpi"><div className="label">Market-data tools</div><div className="value">4</div><div className="sub">exposed over MCP</div></div>}
        <div className="kpi"><div className="label">Data source</div><div className="value" style={{ fontSize: '1.05rem', marginTop: '.5rem' }}>Synthetic sample</div><div className="sub">monthly, 2020 – 2024</div></div>
      </div>
      <Status loading={list.loading} error={list.error} />
      {Object.entries(byCategory).map(([cat, items]) => (
        <section key={cat}>
          <h3>{cat}</h3>
          <div className="cards">
            {items.map((c) => (
              <Link key={c.slug} to={`/commodities/${c.slug}`} className="card" data-cat={c.category}>
                <strong>{c.name}</strong>
                <span className="desc">{c.description}</span>
                <span className="chips">
                  <span className="chip">{c.symbol}</span>
                  <span className="chip">{c.unit}</span>
                  <span className="chip">HS {c.hsCode}</span>
                </span>
              </Link>
            ))}
          </div>
        </section>
      ))}
    </>
  )
}