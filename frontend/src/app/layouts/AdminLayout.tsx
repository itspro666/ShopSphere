import { Outlet, Link, NavLink, useNavigate, useLocation } from 'react-router-dom'
import {
  LayoutDashboard, Package, ShoppingCart, Users,
  BarChart3, Settings, Store, LogOut, ShieldCheck,
  Boxes, ChevronRight, ArrowUpRight,
} from 'lucide-react'
import { useAuth } from '../../features/auth/AuthContext'
import './admin.css'

const navigation = [
  { label: 'Overview', path: '/admin', icon: LayoutDashboard, end: true },
  { label: 'Products', path: '/admin/products', icon: Package },
  { label: 'Inventory', path: '/admin/inventory', icon: Boxes, tag: 'STOCK' },
  { label: 'Orders', path: '/admin/orders', icon: ShoppingCart },
  { label: 'Customers', path: '/admin/users', icon: Users },
  { label: 'Analytics', path: '/admin/analytics', icon: BarChart3 },
  { label: 'Settings', path: '/admin/settings', icon: Settings },
  { label: 'MFA & Recovery', path: '/admin/security', icon: ShieldCheck },
]

function AdminLayout() {
  const { user, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const currentPage = navigation.find(item => item.end
    ? location.pathname === item.path
    : location.pathname.startsWith(item.path))?.label ?? 'Administration'
  const displayName = user?.name?.trim() || 'Administrator'
  const initials = displayName.split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() || 'A'

  function handleLogout() {
    logout()
    navigate('/login', { replace: true })
  }

  return (
    <div className="admin-shell">
      <header className="admin-global-header">
        <Link to="/admin" className="admin-brand-lockup">
          <div className="admin-brand-mark">S<i /></div>
          <div>
            <div className="admin-brand-name">SHOP<span>SPHERE</span></div>
            <div className="admin-brand-caption">COMMERCE CONTROL CENTER</div>
          </div>
        </Link>

        <div className="admin-panel-brand" aria-label="ShopSphere Admin Panel">
          <span className="admin-panel-brand-icon"><ShieldCheck size={24} /></span>
          <span className="admin-panel-brand-copy">
            <strong>Admin Panel</strong>
            <small>SHOPSPHERE COMMERCE CONTROL CENTER</small>
          </span>
        </div>

        <div className="admin-topbar-actions">
          <Link to="/" className="admin-view-store-btn" aria-label="View ShopSphere storefront">
            <Store size={17} />
            <span>View Store</span>
            <ArrowUpRight size={15} />
          </Link>
          <span className="admin-topbar-divider" aria-hidden="true" />
          <div className="admin-user-chip">
            <div className="admin-avatar">{initials}</div>
            <div>
              <strong>{displayName}</strong>
              <span className="admin-role-badge">ADMINISTRATOR</span>
            </div>
          </div>
        </div>
      </header>

      <div className="admin-workspace-row">
        <aside className="admin-sidebar">
          <div className="admin-workspace">
            <div className="admin-workspace-icon"><ShieldCheck size={19} /></div>
            <div className="admin-workspace-copy">
              <strong>Admin workspace</strong>
              <span>Production console</span>
            </div>
            <i className="admin-live-dot" />
          </div>

          <div className="admin-nav-label">WORKSPACE</div>
          <nav className="admin-nav" aria-label="Admin navigation">
            {navigation.map(({ label, path, icon: Icon, end, tag }) => (
              <NavLink key={path} to={path} end={end}
                className={({ isActive }) => `admin-nav-link${isActive ? ' is-active' : ''}`}>
                <Icon size={21} />
                <span>{label}</span>
                {tag && <span className="admin-nav-tag">{tag}</span>}
              </NavLink>
            ))}
          </nav>

          <div className="admin-sidebar-bottom">
            <div className="admin-security-note">
              <ShieldCheck size={17} />
              <div><strong>Protected workspace</strong><span>Role-based access enabled</span></div>
            </div>
            <Link to="/" className="admin-store-link"><Store size={16} /> View storefront <ChevronRight size={14} /></Link>
            <button type="button" onClick={handleLogout} className="admin-signout"><LogOut size={16} /> Sign out</button>
            <div className="admin-sidebar-foot"><span>SHOPSPHERE ADMIN</span><span>V1.0</span></div>
          </div>
        </aside>

        <div className="admin-main-column">
          <div className="admin-breadcrumb-row">
            <div className="admin-breadcrumb">WORKSPACE <i>/</i> <strong>{currentPage.toUpperCase()}</strong></div>
          </div>
          <main className="admin-content"><Outlet /></main>
        </div>
      </div>
    </div>
  )
}

export default AdminLayout
