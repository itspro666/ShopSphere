import { useState } from 'react'
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom'
import {
  ArrowRight,
  Menu,
  X,
  ShoppingBag,
  UserRound,
  LogOut,
  Package,
  Search,
  Truck,
  ShieldCheck,
} from 'lucide-react'
import { useAuth } from '../../features/auth/AuthContext'
import { useCart } from '../../features/cart/CartContext'
import { useCategories } from '../../features/products/hooks/useCategories'

function CustomerLayout() {
  const { user, isAuthenticated, logout } = useAuth()
  const { data: categories = [] } = useCategories()
  const { itemCount } = useCart()
  const navigate = useNavigate()
  const location = useLocation()
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false)

  function closeMobileMenu() {
    setMobileMenuOpen(false)
  }

  function handleLogout() {
    logout()
    closeMobileMenu()
    navigate('/', { replace: true })
  }

  const isActive = (path: string) => location.pathname === path
  const categorySlug = (value: string) => value.toLowerCase().trim().replace(/&/g, 'and').replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '')
  const navItems = [
    { label: 'Home', to: '/' },
    { label: 'Shop All', to: '/products' },
    ...categories.map((category) => ({ label: category, to: `/category/${categorySlug(category)}` })),
  ]

  const cartLink = (
    <Link
      to="/cart"
      onClick={closeMobileMenu}
      aria-label={`Shopping cart, ${itemCount} items`}
      aria-current={isActive('/cart') ? 'page' : undefined}
      className="group inline-flex h-10 items-center gap-2.5 rounded-full border border-stone-200 bg-white px-4 text-sm font-bold text-[#17151d] shadow-sm transition hover:-translate-y-0.5 hover:border-violet-300 hover:shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-violet-500 focus-visible:ring-offset-2"
    >
      <ShoppingBag size={17} className="text-[#24212b]" />
      <span className="hidden sm:inline">Cart</span>
      <span className="grid h-6 min-w-6 place-items-center rounded-full bg-violet-600 px-1 text-[11px] font-extrabold text-white">
        {itemCount > 99 ? '99+' : itemCount}
      </span>
      <ArrowRight size={14} className="text-[#24212b] transition-transform group-hover:translate-x-0.5" />
    </Link>
  )

  return (
    <div className="min-h-screen bg-white text-[#17151d]">
      <div className="bg-[#20202a] px-4 py-2 text-center text-[10px] font-semibold tracking-wide text-white/95 sm:text-xs">
        <div className="mx-auto flex max-w-[1500px] flex-wrap items-center justify-center gap-x-4 gap-y-1">
          <span className="inline-flex items-center gap-2"><Truck size={13} /> Free delivery on orders above â‚¹999</span>
          <span className="hidden text-white/35 sm:inline">|</span>
          <span>Easy returns</span>
          <span className="hidden text-white/35 sm:inline">|</span>
          <span className="inline-flex items-center gap-1.5"><ShieldCheck size={13} /> Secure shopping</span>
          <ArrowRight size={13} className="hidden sm:block" />
        </div>
      </div>

      <header className="sticky top-0 z-40 border-b border-stone-200 bg-white/95 shadow-[0_5px_22px_rgba(31,25,45,0.07)] backdrop-blur-2xl">
        <div className="mx-auto flex min-h-[68px] max-w-[1500px] items-center justify-between gap-4 px-5 sm:px-8 lg:px-10">
          <Link
            to="/"
            onClick={closeMobileMenu}
            className="shrink-0 text-[1.55rem] font-black tracking-[-0.075em] text-[#17151d] sm:text-[1.7rem]"
          >
            ShopSphere<span className="text-violet-400">.</span>
          </Link>

          <nav className="hidden min-w-0 max-w-[48vw] items-center gap-1 overflow-x-auto xl:flex" aria-label="Main navigation">
            {navItems.map((item) => {
              const active = isActive(item.to)
              return (
                <Link
                  key={item.label}
                  to={item.to}
                  className={`rounded-full px-3.5 py-2 text-[12px] font-semibold transition ${
                    active
                      ? 'bg-violet-50 text-violet-800 ring-1 ring-violet-100'
                      : 'text-[#45414d] hover:bg-stone-100 hover:text-[#17151d]'
                  }`}
                >
                  {item.label}
                </Link>
              )
            })}
            {isAuthenticated && (
              <Link to="/orders" className="rounded-full px-3.5 py-2 text-[12px] font-semibold text-[#45414d] transition hover:bg-stone-100 hover:text-[#17151d]">
                My Orders
              </Link>
            )}
          </nav>

          <div className="hidden items-center gap-2 md:flex">
            <Link
              to="/products"
              aria-label="Search products"
              className="inline-flex h-10 items-center gap-3 rounded-full border border-stone-200 bg-stone-50 px-4 text-xs text-stone-500 transition hover:border-violet-300 hover:bg-white"
            >
              <Search size={16} className="text-violet-600" />
              <span className="hidden 2xl:inline">Search products and more...</span>
            </Link>

            {isAuthenticated ? (
              <>
                <Link to="/account" aria-label="My account" className="grid h-10 w-10 place-items-center rounded-full text-stone-600 transition hover:bg-stone-100 hover:text-[#17151d]">
                  <UserRound size={19} />
                </Link>
                <span className="hidden max-w-28 truncate text-xs font-semibold text-stone-600 2xl:inline">{user?.name || 'Account'}</span>
                {user?.role === 'ADMIN' && (
                  <Link to="/admin" className="rounded-full bg-emerald-400/15 px-3 py-2 text-xs font-bold text-emerald-200 transition hover:bg-emerald-400/25">
                    Admin
                  </Link>
                )}
                <button type="button" onClick={handleLogout} className="px-2 text-xs font-semibold text-stone-600 transition hover:text-[#17151d]">
                  Sign out
                </button>
              </>
            ) : (
              <Link to="/login" className="rounded-full px-3 py-2 text-sm font-semibold text-[#33303a] transition hover:bg-stone-100 hover:text-[#17151d]">
                Sign in
              </Link>
            )}
            {cartLink}
          </div>

          <button
            type="button"
            onClick={() => setMobileMenuOpen((open) => !open)}
            className="grid h-10 w-10 place-items-center rounded-full border border-stone-200 text-[#24212b] transition hover:bg-stone-100 md:hidden"
            aria-label={mobileMenuOpen ? 'Close menu' : 'Open menu'}
            aria-expanded={mobileMenuOpen}
          >
            {mobileMenuOpen ? <X size={20} /> : <Menu size={20} />}
          </button>
        </div>

        {mobileMenuOpen && (
          <div className="border-t border-stone-200 bg-white px-5 py-5 shadow-lg md:hidden">
            <nav className="mx-auto flex max-w-[1500px] flex-col gap-1 text-sm font-semibold">
              {navItems.map((item) => (
                <Link key={item.label} to={item.to} onClick={closeMobileMenu} className="rounded-xl px-3 py-3 text-stone-700 transition hover:bg-stone-100 hover:text-[#17151d]">
                  {item.label}
                </Link>
              ))}
              {isAuthenticated ? (
                <>
                  <Link to="/orders" onClick={closeMobileMenu} className="flex items-center gap-2 rounded-xl px-3 py-3 text-stone-700 hover:bg-stone-100"><Package size={16} /> My Orders</Link>
                  <Link to="/account" onClick={closeMobileMenu} className="flex items-center gap-2 rounded-xl px-3 py-3 text-stone-700 hover:bg-stone-100"><UserRound size={16} /> My Account</Link>
                  {user?.role === 'ADMIN' && <Link to="/admin" onClick={closeMobileMenu} className="rounded-xl px-3 py-3 font-bold text-emerald-200 hover:bg-emerald-400/15">Admin Panel</Link>}
                  <button type="button" onClick={handleLogout} className="flex items-center gap-2 rounded-xl px-3 py-3 text-left text-stone-700 hover:bg-stone-100"><LogOut size={16} /> Sign out</button>
                </>
              ) : (
                <Link to="/login" onClick={closeMobileMenu} className="rounded-xl px-3 py-3 text-stone-700 hover:bg-stone-100">Sign in / Register</Link>
              )}
              <div className="pt-3">{cartLink}</div>
            </nav>
          </div>
        )}
      </header>

      <main><Outlet /></main>

      <footer className="mt-8 bg-[#0b0713] text-white">
        <div className="mx-auto grid max-w-[1500px] gap-10 px-5 py-12 sm:px-8 md:grid-cols-[1.5fr_1fr_1fr] lg:px-10">
          <div>
            <Link to="/" className="text-2xl font-black tracking-[-0.075em]">ShopSphere<span className="text-violet-400">.</span></Link>
            <p className="mt-3 max-w-sm text-sm leading-6 text-white/55">Thoughtful technology, groceries, home essentials and everyday favouritesâ€”all in one growing marketplace.</p>
          </div>
          <div>
            <h2 className="text-[10px] font-extrabold uppercase tracking-[0.2em] text-violet-300">Explore</h2>
            <div className="mt-4 flex flex-col gap-3 text-sm text-white/65">
              <Link to="/products" className="transition hover:text-white">Shop all products</Link>
              <Link to="/electronics" className="transition hover:text-white">Electronics</Link>
              <Link to="/groceries" className="transition hover:text-white">Groceries</Link>
              <Link to="/home-kitchen" className="transition hover:text-white">Home & Kitchen</Link>
              <Link to="/fashion" className="transition hover:text-white">Fashion</Link>
            </div>
          </div>
          <div>
            <h2 className="text-[10px] font-extrabold uppercase tracking-[0.2em] text-violet-300">Your ShopSphere</h2>
            <div className="mt-4 flex flex-col gap-3 text-sm text-white/65">
              <Link to={isAuthenticated ? '/account' : '/login'} className="transition hover:text-white">My account</Link>
              <Link to="/orders" className="transition hover:text-white">My orders</Link>
              <Link to="/cart" className="transition hover:text-white">Shopping cart</Link>
              <Link to="/register" className="transition hover:text-white">Create account</Link>
            </div>
          </div>
        </div>
        <div className="border-t border-violet-300/15">
          <div className="mx-auto flex max-w-[1500px] flex-col gap-2 px-5 py-5 text-[11px] text-white/40 sm:flex-row sm:items-center sm:justify-between sm:px-8 lg:px-10">
            <p>Â© {new Date().getFullYear()} ShopSphere. All rights reserved.</p>
            <p>Product availability and prices are confirmed at order time.</p>
          </div>
        </div>
      </footer>
    </div>
  )
}

export default CustomerLayout



