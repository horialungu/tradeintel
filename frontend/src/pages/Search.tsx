import { useState } from 'react'
import { api, type SearchResult } from '../api'
import { PageHead } from '../components/Status'

const EXAMPLES = ['What factors influence copper prices?', 'What does FOB mean?', 'Which HS heading covers refined copper?', 'How do I bake sourdough bread?']

/** Retrieval only: shows what the RAG pipeline finds, with its sources, or that nothing is similar enough. */
export default function Search() {
  const [query, setQuery] = useState('')
  const [result, setResult] = useState<SearchResult | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function run(q: string) {
    if (!q.trim() || busy) return
    setBusy(true); setError(null)
    try { setResult(await api.search(q)) } catch (e) { setError((e as Error).message); setResult(null) } finally { setBusy(false) }
  }

  return (
    <>
      <PageHead title="Document Search" subtitle="Semantic search over the indexed documents. Every passage shows its source, version and page; below the similarity threshold nothing is returned." />
      <form className="searchbar" onSubmit={(e) => { e.preventDefault(); void run(query) }}>
        <input value={query} onChange={(e) => setQuery(e.target.value)} maxLength={500} placeholder="Ask about the indexed documents…" />
        <button disabled={busy || !query.trim()}>{busy ? 'Searching…' : 'Search'}</button>
      </form>
      <div className="suggest" style={{ margin: '.2rem 0 1rem' }}>
        {EXAMPLES.map((x) => <button key={x} type="button" className="secondary" onClick={() => { setQuery(x); void run(x) }}>{x}</button>)}
      </div>
      {error && <div className="alert error">{error}</div>}
      {result && (
        <>
          <div className="stats">
            <div className="kpi"><div className="label">Result</div><div className={`value ${result.grounded ? 'up' : 'down'}`} style={{ fontSize: '1.2rem', marginTop: '.4rem' }}>{result.grounded ? 'Sources found' : "I don't know"}</div><div className="sub">best similarity {result.bestScore}</div></div>
            <div className="kpi"><div className="label">Passages</div><div className="value">{result.passages.length}</div><div className="sub">after rerank and stitching</div></div>
            <div className="kpi"><div className="label">Time</div><div className="value">{(result.latencyMs / 1000).toFixed(1)}s</div><div className="sub">{result.queriesUsed.length} query variant(s)</div></div>
          </div>
          <p className="muted">Normalized query: <code>{result.normalizedQuery}</code>{result.queriesUsed.length > 1 && <> · variants: {result.queriesUsed.slice(1).map((q) => `“${q}”`).join(', ')}</>}</p>
          {result.warnings.map((w, i) => <div key={i} className="alert warn">{w}</div>)}
          {result.passages.map((p, i) => (
            <div key={i} className="passage">
              <div className="passage-head"><span className="cite">{p.header.slice(1, -1).replace('Source: ', '')}</span><span className="muted">similarity {p.score.toFixed(3)} · chunks {p.chunkFrom}–{p.chunkTo}</span></div>
              <div className="passage-text">{p.text}</div>
            </div>
          ))}
        </>
      )}
    </>
  )
}