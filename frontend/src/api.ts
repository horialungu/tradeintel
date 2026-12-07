// Thin client for the gateway. In development the Vite proxy adds the API key. If the gateway still answers 401,
// the user can type a key (kept in localStorage, never in the bundle).
export const getKey = () => localStorage.getItem('gti-api-key') ?? ''
export const setKey = (k: string) => localStorage.setItem('gti-api-key', k)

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
export interface IngestResult { docId: string; status: string; version: number; chunks: number; message: string }

async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  if (getKey()) headers.set('X-API-Key', getKey())
  const res = await fetch(path, { ...init, headers })
  if (!res.ok) {
    let msg = res.statusText
    try { msg = (await res.json()).message ?? msg } catch { /* not JSON */ }
    if (res.status === 401) {
      msg = 'Unauthorized: set the correct API key (top right).'
      window.dispatchEvent(new Event('gti-unauthorized'))
    }
    throw new Error(`${res.status}: ${msg}`)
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
  commodities: () => call<Commodity[]>('/api/commodities'),
  commodity: (key: string) => call<Commodity>(`/api/commodities/${key}`),
  prices: (key: string, from?: string, to?: string) => call<PriceSeries>(`/api/commodities/${key}/prices${qs({ from, to })}`),
  trade: (key: string, year?: string, flow?: string) => call<TradeResult>(`/api/commodities/${key}/trade${qs({ year, flow })}`),
  compare: (a: string, b: string, from?: string, to?: string) => call<Comparison>(`/api/commodities/compare${qs({ a, b, from, to })}`),
  countries: () => call<string[]>('/api/countries'),
  chat: (body: { sessionId?: string; question: string; filters?: Record<string, unknown> }) => call<ChatResponse>('/api/ai/chat', json(body)),
  documents: () => call<ManifestEntry[]>('/api/documents'),
  upload: (form: FormData) => call<IngestResult>('/api/documents', { method: 'POST', body: form }),
  remove: (docId: string) => call<{ message: string }>(`/api/documents/${docId}`, { method: 'DELETE' }),
}