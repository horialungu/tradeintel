// Thin client for the gateway. The login token lives in sessionStorage: it is gone when the tab is closed and it is
// never part of the JavaScript bundle.
const TOKEN_KEY = 'gti-token'
export const getToken = () => sessionStorage.getItem(TOKEN_KEY)
export const setToken = (t: string | null) => (t ? sessionStorage.setItem(TOKEN_KEY, t) : sessionStorage.removeItem(TOKEN_KEY))

export interface Session { token: string; tokenType: string; username: string; role: 'USER' | 'ADMIN'; expiresAt: string }
export interface Me { username: string; role: 'USER' | 'ADMIN' }
export interface Commodity { id: number; slug: string; name: string; category: string; symbol: string; unit: string; description: string; hsCode: string }
export interface PricePoint { date: string; price: number | null }
export interface PriceSeries { commodity: string; currency: string | null; unit: string; frequency: string | null; source: string | null; from: string | null; to: string | null; observations: number; missing: number; points: PricePoint[] }
export interface TradeRow { reporter: string; partner: string; year: number; flow: string; tradeValueUsd: number | null; netWeightKg: number | null; hsCode: string; source: string }
export interface TradeResult { commodity: string; hsCode: string; year: number | null; flow: string | null; rows: number; totalValueUsd: number; flows: TradeRow[] }
export interface SeriesSummary { commodity: string; unit: string; currency: string; average: number | null; min: number | null; max: number | null; changePercent: number | null; observations: number }
export interface Comparison { a: SeriesSummary; b: SeriesSummary; warnings: string[] }
export interface Source { docId: string; title: string; source: string; version: number; pageFrom: number | null; pageTo: number | null; header: string; snippet: string }
export interface ChatResponse { sessionId: string; answer: string; sources: Source[]; marketDataUsed: boolean; toolCalls: string[]; grounded: boolean; warnings: string[] }
export interface ManifestEntry { docId: string; fileName: string; title: string; checksum: string; version: number; ingestedAt: string; embeddingModel: string; chunkCount: number; metadata: Record<string, string> }
export interface Passage { docId: string; title: string; source: string; version: number | null; pageFrom: number | null; pageTo: number | null; chunkFrom: number; chunkTo: number; score: number; header: string; text: string }
export interface SearchResult { query: string; normalizedQuery: string; queriesUsed: string[]; grounded: boolean; bestScore: number; passages: Passage[]; warnings: string[]; latencyMs: number }
export interface Reconciliation { documentsInManifest: number; documentsInVectorStore: number; drift: { docId: string; fileName: string; expectedChunks: number; actualChunks: number }[]; orphanDocIds: string[]; zeroDrift: boolean }
export interface ReindexReport { considered: number; reindexed: number; failures: string[] }
export interface IngestResult { docId: string; status: string; version: number; chunks: number; message: string }

async function call<T>(path: string, init: RequestInit = {}, authenticated = true): Promise<T> {
  const headers = new Headers(init.headers)
  const token = getToken()
  if (authenticated && token) headers.set('Authorization', `Bearer ${token}`)
  const res = await fetch(path, { ...init, headers })
  if (!res.ok) {
    let msg = res.statusText
    try { msg = (await res.json()).message ?? msg } catch { /* not JSON */ }
    if (res.status === 401 && authenticated) {
      // the token is missing, expired or invalid: the app returns to the login page
      window.dispatchEvent(new Event('gti-unauthorized'))
      msg = 'Your session has ended. Please sign in again.'
    }
    if (res.status === 403) msg = 'You do not have permission to do that (administrators only).'
    throw new Error(msg)
  }
  return res.json() as Promise<T>
}
const json = (body: unknown): RequestInit => ({ method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) })
const qs = (o: Record<string, string | number | undefined>) => {
  const p = new URLSearchParams()
  Object.entries(o).forEach(([k, v]) => v !== undefined && v !== '' && p.set(k, String(v)))
  const s = p.toString()
  return s ? `?${s}` : ''
}

export const api = {
  login: (username: string, password: string) => call<Session>('/api/auth/login', json({ username, password }), false),
  register: (username: string, password: string) => call<Me>('/api/auth/register', json({ username, password }), false),
  me: () => call<Me>('/api/auth/me'),
  commodities: () => call<Commodity[]>('/api/commodities'),
  commodity: (key: string) => call<Commodity>(`/api/commodities/${key}`),
  prices: (key: string, from?: string, to?: string) => call<PriceSeries>(`/api/commodities/${key}/prices${qs({ from, to })}`),
  trade: (key: string, year?: string, flow?: string) => call<TradeResult>(`/api/commodities/${key}/trade${qs({ year, flow })}`),
  compare: (a: string, b: string, from?: string, to?: string) => call<Comparison>(`/api/commodities/compare${qs({ a, b, from, to })}`),
  countries: () => call<string[]>('/api/countries'),
  chat: (body: { sessionId?: string; question: string; filters?: Record<string, unknown> }) => call<ChatResponse>('/api/ai/chat', json(body)),
  documents: () => call<ManifestEntry[]>('/api/documents'),
  upload: (form: FormData) => call<IngestResult>('/api/documents', { method: 'POST', body: form }),
  search: (query: string) => call<SearchResult>('/api/rag/search', json({ query })),
  reconcile: () => call<Reconciliation>('/api/documents/reconcile'),
  reindex: (force = false) => call<ReindexReport>(`/api/documents/reindex?force=${force}`, { method: 'POST' }),
  chunks: (docId: string, limit = 20) => call<Record<string, unknown>[]>(`/api/documents/${docId}/chunks?limit=${limit}`),
  remove: (docId: string) => call<{ message: string }>(`/api/documents/${docId}`, { method: 'DELETE' }),
}