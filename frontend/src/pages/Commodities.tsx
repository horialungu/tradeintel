import { useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'
import { useLoad } from '../components/useLoad'
import { PageHead, Status } from '../components/Status'

export default function Commodities() {
  const { data, error, loading } = useLoad(() => api.commodities(), [])
  const [category, setCategory] = useState('')
  const categories = [...new Set((data ?? []).map((c) => c.category))]
  const shown = (data ?? []).filter((c) => !category || c.category === category)
  return (
    <>
      <PageHead title="Commodities" subtitle="The catalog with units and customs (HS) headings." />
      <div className="row">
        <label>Category
          <select value={category} onChange={(e) => setCategory(e.target.value)}>
            <option value="">All categories</option>
            {categories.map((c) => <option key={c}>{c}</option>)}
          </select>
        </label>
      </div>
      <Status loading={loading} error={error} />
      <div className="table-wrap">
        <table>
          <thead><tr><th>Name</th><th>Category</th><th>Unit</th><th>HS heading</th><th>Description</th></tr></thead>
          <tbody>
            {shown.map((c) => (
              <tr key={c.slug}>
                <td><Link to={`/commodities/${c.slug}`}><strong>{c.name}</strong></Link></td>
                <td><span className="chip cat" data-cat={c.category}>{c.category}</span></td>
                <td>{c.unit}</td><td>{c.hsCode}</td><td>{c.description}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}