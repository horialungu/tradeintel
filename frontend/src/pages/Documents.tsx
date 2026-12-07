import { useState } from 'react'
import { api } from '../api'
import { useAuth } from '../auth'
import { useLoad } from '../components/useLoad'
import { PageHead, Status } from '../components/Status'

export default function Documents() {
  const { user } = useAuth()
  const isAdmin = user?.role === 'ADMIN'
  const [refresh, setRefresh] = useState(0)
  const docs = useLoad(() => api.documents(), [refresh])
  const [message, setMessage] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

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
      setMessage(`${r.status.replace('_', ' ').toLowerCase()}: version ${r.version}, ${r.chunks} chunks. ${r.message}`)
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
    try { setMessage((await api.remove(docId)).message); setRefresh((n) => n + 1) }
    catch (err) { setError((err as Error).message) }
  }

  const list = docs.data ?? []
  return (
    <>
      <PageHead title="Document Library" subtitle="Upload PDF, DOCX or TXT files. They are chunked, embedded and indexed so the assistant can cite them." />
      {!isAdmin && (
        <div className="alert warn">Only administrators can add or remove documents. You can browse what is indexed and ask the assistant about it.</div>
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
        <button disabled={busy}>{busy ? 'Indexing…' : 'Upload and index'}</button>
      </form>
      )}
      {message && <div className="alert ok">{message}</div>}
      {error && <div className="alert error">{error}</div>}

      <h3>Indexed documents <span className="muted">({list.length})</span></h3>
      <Status loading={docs.loading} error={docs.error} />
      {!docs.loading && list.length === 0 && <div className="panel empty">No documents yet. Upload one above to get started.</div>}
      {list.length > 0 && (
        <div className="table-wrap">
          <table>
            <thead><tr><th>File</th><th>Commodity</th><th className="num">Version</th><th className="num">Chunks</th><th>Indexed at</th><th>Embedding model</th>{isAdmin && <th />}</tr></thead>
            <tbody>
              {list.map((d) => (
                <tr key={d.docId}>
                  <td><strong>{d.fileName}</strong><div className="muted">{d.docId}</div></td>
                  <td>{d.metadata?.commodity ?? '—'}</td>
                  <td className="num">{d.version}</td><td className="num">{d.chunkCount}</td>
                  <td>{d.ingestedAt.slice(0, 19).replace('T', ' ')}</td>
                  <td><span className="chip">{d.embeddingModel}</span></td>
                  {isAdmin && <td><button className="danger" onClick={() => void remove(d.docId, d.fileName)}>Delete</button></td>}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}