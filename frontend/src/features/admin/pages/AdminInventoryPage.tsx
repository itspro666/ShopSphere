import { useCallback, useEffect, useState } from 'react'
import { AlertCircle, Boxes, CheckCircle2, RefreshCw, ShieldCheck } from 'lucide-react'
import { adminService, type AdminProduct, type AdminProductSummary } from '../../../services/api/adminService'

const money = (value: number) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 2 }).format(value)

function AdminInventoryPage() {
  const [summary, setSummary] = useState<AdminProductSummary | null>(null)
  const [lowStock, setLowStock] = useState<AdminProduct[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const [nextSummary, nextLowStock] = await Promise.all([adminService.getSummary(), adminService.getLowStock()])
      setSummary(nextSummary)
      setLowStock(nextLowStock)
    } catch {
      setError('Could not load inventory health. Confirm your ADMIN session and the Product Service health.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    const timer = window.setTimeout(() => { void load() }, 0)
    return () => window.clearTimeout(timer)
  }, [load])

  const stats = summary ? [
    ['Total units', summary.totalUnits.toLocaleString('en-IN')],
    ['Low-stock products', summary.lowStockProducts.toLocaleString('en-IN')],
    ['Active products', summary.activeProducts.toLocaleString('en-IN')],
    ['Inactive products', summary.inactiveProducts.toLocaleString('en-IN')],
  ] : []

  return (
    <div>
      <div className="admin-page-head">
        <div>
          <div className="admin-kicker"><Boxes size={13} /> INVENTORY VISIBILITY <span style={{ color: '#53627a' }}>/</span> 04</div>
          <h1 className="admin-page-title">Stock, at a glance.</h1>
          <p className="admin-page-subtitle">Read-only inventory health from the Product Service catalogue authority.</p>
        </div>
        <button className="admin-secondary-btn" onClick={() => void load()} disabled={loading}><RefreshCw size={13} className={loading ? 'animate-spin' : ''} /> Refresh</button>
      </div>
      {error && <div className="admin-result error" role="alert"><AlertCircle size={14} style={{ verticalAlign: 'middle', marginRight: 7 }} />{error}</div>}
      {loading && !summary ? <div className="admin-loading">Loading inventory health…</div> : <>
        <section className="admin-stat-grid">
          {stats.map(([label, value]) => <div className="admin-stat-card" key={label}><div className="admin-stat-label">{label}</div><div className="admin-stat-value">{value}</div></div>)}
        </section>
        <section className="admin-panel" style={{ marginTop: 16 }}>
          <div className="admin-panel-head"><div><div className="admin-panel-title">Low-stock watchlist</div><div className="admin-panel-caption">Products at or below the Product Service low-stock threshold</div></div><span className="admin-stock-pill ok"><ShieldCheck size={12} /> SOURCE: CATALOGUE</span></div>
          {!lowStock.length ? <div className="admin-empty"><CheckCircle2 size={22} style={{ display: 'block', margin: '0 auto 10px', color: '#6ee7d2' }} />No products are currently below the low-stock threshold.</div> : <div className="admin-table-wrap"><table className="admin-table"><thead><tr><th>PRODUCT</th><th>SKU</th><th>CATEGORY</th><th>AVAILABLE</th><th>PRICE</th><th>STATUS</th></tr></thead><tbody>{lowStock.map((product) => <tr key={product.id}><td><strong>{product.name}</strong></td><td>{product.sku}</td><td>{product.category}</td><td><span className="admin-stock-pill low">{product.availableStock}</span></td><td>{money(product.price)}</td><td>{product.active ? 'ACTIVE' : 'INACTIVE'}</td></tr>)}</tbody></table></div>}
        </section>
        <p className="mt-4 text-xs text-muted">This screen does not invent stock or perform adjustments. Inventory reservations and releases remain governed by the order/product event workflow.</p>
      </>}
    </div>
  )
}

export default AdminInventoryPage
