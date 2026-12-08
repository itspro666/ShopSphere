import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import {
  Package, Upload, Boxes, ShoppingCart,
  BarChart3, ArrowUpRight, ShieldCheck,
} from 'lucide-react'
import { adminService, type AdminProductSummary } from '../../../services/api/adminService'

const shortcuts = [
  {
    title: 'Manage products',
    description: 'Browse and maintain your product catalogue.',
    path: '/admin/products',
    icon: Package,
  },
  {
    title: 'Bulk product import',
    description: 'Import a catalogue using the CSV workflow.',
    path: '/admin/products',
    icon: Upload,
  },
  {
    title: 'Inventory',
    description: 'Access stock-management tools.',
    path: '/admin/inventory',
    icon: Boxes,
  },
  {
    title: 'Orders',
    description: 'Order-management module is being prepared.',
    path: '/admin/orders',
    icon: ShoppingCart,
  },
]

function AdminDashboardPage() {
  const { user } = useAuth()
  const displayName = user?.name?.trim() || 'Administrator'
  const [summary, setSummary] = useState<AdminProductSummary | null>(null)
  const [summaryError, setSummaryError] = useState('')
  useEffect(() => {
    const timer = window.setTimeout(() => {
      void adminService.getSummary().then(setSummary).catch(() => setSummaryError('Catalogue summary is currently unavailable.'))
    }, 0)
    return () => window.clearTimeout(timer)
  }, [])

  return (
    <div>
      <div className="admin-page-head">
        <div>
          <div className="admin-kicker"><ShieldCheck size={13} /> CONTROL CENTER</div>
          <h1 className="admin-page-title">Good to see you, <span className="admin-greeting-name">{displayName}.</span></h1>
          <p className="admin-page-subtitle">
            Your ShopSphere operations workspace. Manage your catalogue and
            access the tools available in this release.
          </p>
        </div>
        <Link to="/admin/products" className="admin-primary-btn">
          <Package size={15} /> Manage catalogue <ArrowUpRight size={14} />
        </Link>
      </div>

      <section className="admin-overview-banner">
        <div className="admin-kicker">SHOPSPHERE OPERATIONS</div>
        <h2>Your commerce workspace, in one place.</h2>
        <p>
          Start with product catalogue management and bulk imports.
          Additional operational modules will be enabled as their backend
          workflows are completed and verified.
        </p>
        <div className="admin-overview-actions">
          <Link to="/admin/products" className="admin-primary-btn">
            Open products <ArrowUpRight size={14} />
          </Link>
        </div>
      </section>

      {summary && <section className="admin-stat-grid" style={{ marginTop: 18 }}>
        {[
          ['Products', summary.totalProducts.toLocaleString('en-IN')],
          ['Active', summary.activeProducts.toLocaleString('en-IN')],
          ['Categories', summary.activeCategories.toLocaleString('en-IN')],
          ['Low stock', summary.lowStockProducts.toLocaleString('en-IN')],
        ].map(([label, value]) => <div className="admin-stat-card" key={label}><div className="admin-stat-label">{label}</div><div className="admin-stat-value">{value}</div></div>)}
      </section>}
      {summaryError && <p role="alert" className="mt-4 text-xs text-amber-900">{summaryError}</p>}

      <div className="admin-page-head" style={{ marginTop: 30, marginBottom: 15 }}>
        <div>
          <div className="admin-kicker">QUICK ACCESS</div>
          <h2 style={{ margin: '8px 0 0', color: '#eaf1fb', fontSize: 17 }}>
            Operations
          </h2>
        </div>
      </div>

      <section className="admin-shortcut-grid">
        {shortcuts.map(({ title, description, path, icon: Icon }) => (
          <Link key={title} to={path} className="admin-shortcut">
            <div className="admin-shortcut-icon"><Icon size={17} /></div>
            <span>
              <strong>{title}</strong>
              <small>{description}</small>
            </span>
            <ArrowUpRight size={14} style={{ marginLeft: 'auto', color: '#8291a8' }} />
          </Link>
        ))}
      </section>

      <section className="admin-panel" style={{ marginTop: 17 }}>
        <div className="admin-panel-head">
          <div>
            <div className="admin-panel-title">Platform status</div>
            <div className="admin-panel-caption">Current interface availability</div>
          </div>
          <span className="admin-stock-pill ok">ADMIN ACCESS ACTIVE</span>
        </div>
        <div className="admin-panel-body">
          <div className="admin-helper-item">
            <ShieldCheck size={16} />
            <span>Admin authentication and role-protected routing are active.</span>
          </div>
          <div className="admin-helper-item" style={{ marginTop: 12 }}>
            <Package size={16} />
            <span>Product catalogue and bulk-import interface are available.</span>
          </div>
          <div className="admin-helper-item" style={{ marginTop: 12 }}>
            <BarChart3 size={16} />
            <span>Catalogue metrics above are live Product Service data; modules without backend contracts remain labelled as upcoming.</span>
          </div>
        </div>
      </section>
    </div>
  )
}

export default AdminDashboardPage

