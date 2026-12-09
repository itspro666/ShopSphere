import { ArrowRight, ArrowUpRight, CheckCircle2, ShieldCheck, Sparkles } from 'lucide-react'
import { Link } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { useAuth } from '../../auth/AuthContext'
import { useProducts } from '../../products/hooks/useProducts'
import { useCategories } from '../../products/hooks/useCategories'
import {
  accountProfileQueryKey,
  phoneVerificationService,
} from '../../../services/api/phoneVerificationService'
import ProductGrid from '../../products/components/ProductGrid'

const categoryLinks = [
  { label: 'Electronics', to: '/electronics', tone: 'home-category-link--electronics' },
  { label: 'Fashion', to: '/fashion', tone: 'home-category-link--fashion' },
  { label: 'Groceries', to: '/groceries', tone: 'home-category-link--groceries' },
  { label: 'Home & Kitchen', to: '/home-kitchen', tone: 'home-category-link--home' },
]

function HomePage() {
  const { user, isAuthenticated } = useAuth()
  const { data: products, isLoading, isError } = useProducts()
  const { data: categories = [] } = useCategories()
  const profileQuery = useQuery({
    queryKey: accountProfileQueryKey(user?.userId ?? 'unauthenticated'),
    queryFn: phoneVerificationService.getProfile,
    enabled: Boolean(user?.userId),
    staleTime: 30_000,
    retry: 1,
  })
  const featuredProducts = (products ?? []).filter((product) => product.availableStock > 0).slice(0, 8)

  return (
    <div className="min-h-screen bg-white text-[#17151d]">
      <section className="home-welcome-hero">
        <div className="home-welcome-copy">
          <p className="home-welcome-eyebrow"><Sparkles size={14} /> YOUR EVERYDAY MARKETPLACE</p>
          <h1>Everyday finds.<span>All in one place.</span></h1>
          <p>Discover thoughtful technology, fresh groceries, personal style and little upgrades that make home feel even better.</p>
          <div className="mt-7 flex flex-wrap gap-3">
            <Link to="/products" className="home-welcome-primary">Explore the catalogue<ArrowRight size={17} /></Link>
            <Link to="/register" className="home-welcome-secondary">Join ShopSphere<ArrowUpRight size={16} /></Link>
          </div>
          <div className="mt-8 flex flex-wrap gap-x-6 gap-y-3 text-xs font-semibold text-white/75">
            <span className="inline-flex items-center gap-2"><CheckCircle2 size={16} /> Curated everyday picks</span>
            <span className="inline-flex items-center gap-2"><ShieldCheck size={16} /> Secure customer accounts</span>
          </div>
        </div>
        <div className="home-welcome-orbit home-welcome-orbit--one" />
        <div className="home-welcome-orbit home-welcome-orbit--two" />
        <div className="home-welcome-decoration" aria-hidden="true">
          <span>SHOP</span><span>DISCOVER</span><span>ENJOY</span>
        </div>
      </section>

      <section className="mx-auto max-w-[1500px] px-5 py-10 sm:px-8 lg:px-10">
        <div className="flex flex-wrap items-end justify-between gap-4">
          <div>
            <p className="text-[10px] font-extrabold uppercase tracking-[0.22em] text-violet-700">Find your corner</p>
            <h2 className="mt-2 text-3xl font-extrabold tracking-[-0.055em] text-[#191720]">Shop by category</h2>
            <p className="mt-2 text-sm text-stone-500">Four dedicated storefronts, each with its own collection.</p>
          </div>
        </div>
        <div className="mt-6 grid grid-cols-2 gap-3 lg:grid-cols-4">
          {categoryLinks.map((item) => (
            <Link key={item.label} to={item.to} className={`home-category-link ${item.tone}`}>
              <span>{item.label}</span><ArrowUpRight size={17} />
            </Link>
          ))}
        </div>
      </section>

      <section className="mx-auto max-w-[1500px] px-5 pb-16 pt-4 sm:px-8 lg:px-10">
        <div className="flex flex-wrap items-end justify-between gap-4 border-b border-stone-200 pb-5">
          <div>
            <p className="text-[10px] font-extrabold uppercase tracking-[0.22em] text-violet-700">From the live catalogue</p>
            <h2 className="mt-2 text-3xl font-extrabold tracking-[-0.055em] text-[#191720]">Popular picks</h2>
            <p className="mt-2 text-sm text-stone-500">A few good things worth discovering.</p>
          </div>
          <Link to="/products" className="inline-flex items-center gap-2 text-sm font-bold text-violet-700 hover:gap-3">Shop the catalogue<ArrowRight size={16} /></Link>
        </div>
        {isLoading && <div className="py-16 text-center text-sm text-stone-500">Loading featured products…</div>}
        {isError && <div className="mt-8 rounded-2xl border border-stone-200 p-8 text-center text-sm text-stone-500">The catalogue is temporarily unavailable. Please visit the shop again shortly.</div>}
        {!isLoading && !isError && featuredProducts.length > 0 && <div className="mt-7"><ProductGrid products={featuredProducts} /></div>}
        {!isLoading && !isError && featuredProducts.length === 0 && <div className="mt-8 rounded-2xl border border-stone-200 p-8 text-center text-sm text-stone-500">New products will appear here when they are added to the catalogue.</div>}
        {isAuthenticated && (
          <div className="mt-8 flex flex-wrap gap-x-6 gap-y-2 border-t border-stone-200 pt-5 text-xs text-stone-500">
            <span>Email: {profileQuery.isLoading ? 'Checking…' : profileQuery.isError ? 'Status unavailable' : profileQuery.data?.emailVerified ? 'Verified' : 'Not verified'}</span>
            <span>Phone: {profileQuery.isLoading ? 'Checking…' : profileQuery.isError ? 'Status unavailable' : profileQuery.data?.phoneVerified ? 'Verified' : 'Not verified'}</span>
            <span>Categories: {categories.length || 'Loading…'}</span>
          </div>
        )}
      </section>
    </div>
  )
}

export default HomePage
