import { useState } from 'react'
import { api, type ManifestEntry, type Reconciliation } from '../api'
import { useAuth } from '../auth'
import { SHOW_EXTRAS } from '../features'
import { useLoad } from '../components/useLoad'
import { PageHead, Status } from '../components/Status'

interface Viewing { doc: ManifestEntry; chunks: Record<string, unknown>[] }

export default function Documents() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'
  const [refresh, setRefresh] = useState(0)
  const docs = useLoad(() => api.documents(), [refresh])
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [rec, setRec] = useState<Reconciliation | null>(null)
  const [viewing, setViewing] = useState<Viewing | null>(null)

  async function upload(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const formEl = e.currentTarget
    const form = new FormData(formEl)
    const file = form.get('file') as File
    if (!file || file.size === 0) { setError('Choose a PDF, DOCX or TXT file first.'); return }
    for (const [k, v] of [...form.entries()]) if (typeof v === 'string' && v.trim() === '') form.delete(k)
    setBusy(true); setError(null); setMessage(null)
    try {
      const r = await api.upload(form)
      setMessage(`${r.status.replace(/_/g, ' ').toLowerCase()}: version ${r.version}, ${r.chunks} chunks. ${r.message}`)
      formEl.reset()
      setRefresh((n) => n + 1)
    } catch (err) {
      setError((err as Error).message)
    } finally {
      setBusy(false)
    }
  }

  async function remove(docId: string, name: string) {
    if (!window.confirm(`Delete "${name}" and all its chunks from the index?`)) return
    setError(null)
    try { setMessage((await api.remove(docId)).message); setRec(null); setViewing(null); setRefresh((n) => n + 1) }
    catch (err) { setError((err as Error).message) }
  }

  async function reconcile() {
    setError(null); setMessage(null)
    try { setRec(await api.reconcile()) } catch (err) { setError((err as Error).message) }
  }

  async function reindex() {
    if (!window.confirm('Re-embed every document that was indexed with another embedding model?')) return
    setBusy(true); setError(null); setMessage(null)
    try {
      const r = await api.reindex(false)
      setMessage(`Re-index finished: ${r.reindexed} of ${r.considered} document(s) re-embedded.${r.failures.length ? ' Failures: ' + r.failures.join('; ') : ''}`)
      setRec(null); setRefresh((n) => n + 1)
    } catch (err) { setError((err as Error).message) } finally { setBusy(false) }
  }

  async function showChunks(doc: ManifestEntry) {
    setError(null)
    try { setViewing({ doc, chunks: await api.chunks(doc.docId, 20) }) } catch (err) { setError((err as Error).message) }
  }

  const list = docs.data ?? []
  return (
    <>
      <PageHead title="Document Library" subtitle={SHOW_EXTRAS
        ? 'Upload PDF, DOCX or TXT files. They are chunked, embedded and indexed so the assistant can cite them.'
        : 'Upload PDF, DOCX or TXT files. They are chunked, embedded and indexed so they can be searched with cited sources.'} />
      {!isAdmin && (
        <div className="alert warn">Only administrators can add or remove documents. You can browse what is indexed and search it.</div>
      )}
      {isAdmin && (
        <form className="upload" onSubmit={upload}>
          <input type="file" name="file" accept=".pdf,.docx,.txt" />
          <label>Title<input name="title" placeholder="Optional" /></label>
          <label>Commodity<input name="commodity" placeholder="e.g. copper" /></label>
          <label>Category<input name="category" placeholder="e.g. metals" /></label>
          <label>Country<input name="country" placeholder="e.g. global" /></label>
          <label>Source<input name="sourceName" placeholder="e.g. World Bank" /></label>
          <label>Year<input name="publicationYear" placeholder="e.g. 2024" /></label>
          <button disabled={busy}>{busy ? 'Working…' : 'Upload and index'}</button>
        </form>
      )}
      {message && <div className="alert ok">{message}</div>}
      {error && <div className="alert error">{error}</div>}

      {isAdmin && (
        <>
          <h3>Index health</h3>
          <div className="row" style={{ margin: '.2rem 0 .6rem' }}>
            <button className="secondary" onClick={() => void reconcile()}>Run reconciliation</button>
            <button className="secondary" disabled={busy} onClick={() => void reindex()}>Re-index with the current model</button>
            <span className="muted">Compares the manifest with the vector database, and re-embeds documents indexed with another model.</span>
          </div>
          {rec && (
            <div className={`alert ${rec.zeroDrift ? 'ok' : 'error'}`}>
              <strong>{rec.zeroDrift ? 'Zero drift.' : 'Drift detected.'}</strong>{' '}
              {rec.documentsInManifest} document(s) in the manifest, {rec.documentsInVectorStore} in the vector database,
              {' '}{rec.drift.length} with a different chunk count, {rec.orphanDocIds.length} orphaned.
              {rec.drift.map((d) => <div key={d.docId}>{d.fileName}: manifest {d.expectedChunks}, vector database {d.actualChunks}</div>)}
              {rec.orphanDocIds.map((id) => <div key={id}>Orphaned vectors: {id}</div>)}
            </div>
          )}
        </>
      )}

      <h3>Indexed documents (manifest) <span className="muted">({list.length})</span></h3>
      <Status loading={docs.loading} error={docs.error} />
      {!docs.loading && list.length === 0 && <div className="panel empty">No documents yet.{isAdmin ? ' Upload one above to get started.' : ''}</div>}
      {list.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead><tr><th>File</th><th>Commodity</th><th className="num">Version</th><th className="num">Chunks</th><th>Checksum</th><th>Indexed at</th><th>Embedding model</th>{isAdmin && <th />}</tr></thead>
            <tbody>
              {list.map((d) => (
                <tr key={d.docId}>
                  <td><strong>{d.fileName}</strong><div className="muted">{d.docId}</div></td>
                  <td>{d.metadata?.commodity ?? '—'}</td>
                  <td className="num">{d.version}</td><td className="num">{d.chunkCount}</td>
                  <td><code>{d.checksum.slice(0, 10)}…</code></td>
                  <td>{d.ingestedAt.slice(0, 19).replace('T', ' ')}</td>
                  <td><span className="chip">{d.embeddingModel}</span></td>
                  {isAdmin && (
                    <td className="actions">
                      <button className="secondary" onClick={() => void showChunks(d)}>Chunks</button>
                      <button className="danger" onClick={() => void remove(d.docId, d.fileName)}>Delete</button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {viewing && (
        <>
          <h3>Chunks of {viewing.doc.fileName} <span className="muted">({viewing.chunks.length} shown)</span> <button className="secondary" style={{ marginLeft: '.6rem' }} onClick={() => setViewing(null)}>Close</button></h3>
          {viewing.chunks.map((c, i) => (
            <div key={i} className="passage">
              <div className="passage-head">
                <span className="cite">chunk {String(c.chunk_index)}</span>
                <span className="muted">page {c.page === undefined ? '—' : String(c.page)} · version {String(c.version)} · doc_id {String(c.doc_id)} · checksum {String(c.checksum).slice(0, 10)}…</span>
              </div>
              <div className="passage-text">{String(c.doc_content ?? '')}</div>
            </div>
          ))}
        </>
      )}
    </>
  )
}