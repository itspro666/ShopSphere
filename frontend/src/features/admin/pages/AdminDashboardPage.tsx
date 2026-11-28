import { Link } from 'react-router-dom'
import { useAuth } from '../../auth/AuthContext'
import {
  Package, Upload, Boxes, ShoppingCart,
  BarChart3, ArrowUpRight, ShieldCheck,
} from 'lucide-react'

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
            <span>Unimplemented operational modules are labelled as upcoming; no sample metrics are displayed.</span>
          </div>
        </div>
      </section>
    </div>
  )
}

export default AdminDashboardPage

