import { useEffect, useRef, useState } from 'react'
import { api, type ChatResponse } from '../api'
import { Markdown } from '../components/Markdown'
import { PageHead } from '../components/Status'

interface Message { question: string; reply?: ChatResponse; error?: string }

const SUGGESTIONS = [
  'What factors influence copper prices?',
  'How did copper prices change in 2022?',
  'Compare gold and silver in 2023',
  'What does FOB mean in international trade?',
  'Which HS heading covers refined copper?',
]

export default function Assistant() {
  const [messages, setMessages] = useState<Message[]>([])
  const [question, setQuestion] = useState('')
  const [commodity, setCommodity] = useState('')
  const [yearFrom, setYearFrom] = useState('')
  const [sessionId, setSessionId] = useState<string | undefined>()
  const [busy, setBusy] = useState(false)
  const endRef = useRef<HTMLDivElement>(null)

  useEffect(() => { endRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }) }, [messages])

  async function send(text: string) {
    const q = text.trim()
    if (!q || busy) return
    setBusy(true)
    setQuestion('')
    const index = messages.length
    setMessages((m) => [...m, { question: q }])
    try {
      const reply = await api.chat({
        sessionId, question: q,
        filters: { commodity: commodity || undefined, yearFrom: yearFrom ? Number(yearFrom) : undefined },
      })
      setSessionId(reply.sessionId)
      setMessages((m) => m.map((x, i) => (i === index ? { ...x, reply } : x)))
    } catch (e) {
      setMessages((m) => m.map((x, i) => (i === index ? { ...x, error: (e as Error).message } : x)))
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="chat-shell">
      <PageHead title="AI Assistant" subtitle="Answers combine indexed documents (with citations) and market-data tools over MCP. No financial advice." />
      <div className="row" style={{ margin: 0 }}>
        <label>Commodity filter <input value={commodity} onChange={(e) => setCommodity(e.target.value)} placeholder="e.g. copper" /></label>
        <label>Documents from year <input value={yearFrom} onChange={(e) => setYearFrom(e.target.value)} placeholder="e.g. 2020" size={8} /></label>
        <button className="secondary" onClick={() => { setMessages([]); setSessionId(undefined) }} disabled={messages.length === 0}>New conversation</button>
      </div>

      {messages.length === 0 && (
        <div className="panel pad">
          <div className="muted" style={{ marginBottom: '.6rem' }}>Try asking:</div>
          <div className="suggest">
            {SUGGESTIONS.map((s) => <button key={s} className="secondary" onClick={() => void send(s)}>{s}</button>)}
          </div>
        </div>
      )}

      <div className="chat">
        {messages.map((m, i) => (
          <div key={i} className="chat-turn">
            <div className="msg user"><div className="avatar">You</div><div className="bubble user">{m.question}</div></div>
            <div className="msg bot" style={{ marginTop: '.8rem' }}>
              <div className="avatar">AI</div>
              <div className="bubble bot">
                {!m.reply && !m.error && <span className="typing"><i /><i /><i /></span>}
                {m.error && <div className="alert error" style={{ margin: 0 }}>{m.error}</div>}
                {m.reply && (
                  <>
                    <Markdown text={m.reply.answer} />
                    {m.reply.warnings.map((w, k) => <div key={k} className="alert warn">{w}</div>)}
                    {(m.reply.toolCalls.length > 0 || m.reply.sources.length > 0) && (
                      <div className="meta">
                        {[...new Set(m.reply.toolCalls)].map((t) => <span key={t} className="tag tool">MCP · {t}</span>)}
                        {m.reply.sources.length > 0 && <span className="tag doc">{m.reply.sources.length} document source{m.reply.sources.length > 1 ? 's' : ''}</span>}
                      </div>
                    )}
                    {m.reply.sources.length > 0 && (
                      <details className="sources">
                        <summary>Show sources</summary>
                        {m.reply.sources.map((s, k) => (
                          <div key={k} className="source"><code>{s.header}</code><div className="muted">{s.snippet}</div></div>
                        ))}
                      </details>
                    )}
                  </>
                )}
              </div>
            </div>
          </div>
        ))}
        <div ref={endRef} />
      </div>

      <div className="composer">
        <form onSubmit={(e) => { e.preventDefault(); void send(question) }}>
          <input value={question} onChange={(e) => setQuestion(e.target.value)} maxLength={1000}
                 placeholder="Ask about prices, trade flows, Incoterms, HS codes…" />
          <button disabled={busy || !question.trim()}>{busy ? 'Thinking…' : 'Ask'}</button>
        </form>
      </div>
    </div>
  )
}