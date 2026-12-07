export function Status({ loading, error }: { loading: boolean; error: string | null }) {
  if (error) return <div className="alert error">{error}</div>
  if (loading) return <div className="loading"><span className="spinner" />Loading…</div>
  return null
}

export function PageHead({ title, subtitle }: { title: string; subtitle?: string }) {
  return (
    <div className="page-head">
      <h2>{title}</h2>
      {subtitle && <p>{subtitle}</p>}
    </div>
  )
}

export const fmt = (n: number | null | undefined, digits = 2) =>
  n === null || n === undefined ? '—' : n.toLocaleString(undefined, { maximumFractionDigits: digits })