import {
  ArrowRight,
  ArrowUpRight,
  CheckCircle2,
  House,
  Package,
  ShieldCheck,
  Shirt,
  ShoppingBasket,
} from 'lucide-react'
import './HomePage.css'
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

import electronicsImage from '../../../assets/collection-electronics.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'

type PromoCategory = {
  name: string
  eyebrow: string
  headline: string
  accent: string
  description: string
  image: string
  imageAlt: string
  caption: string
  primaryLabel: string
  secondaryLabel: string
  benefitOne: string
  benefitTwo: string
  theme: 'electronics' | 'fashion' | 'groceries' | 'home'
  icon: typeof Package
}

const promoCategories: PromoCategory[] = [
  {
    name: 'Electronics',
    eyebrow: 'Technology for every day',
    headline: 'Find your next',
    accent: 'good thing.',
    description: 'Discover smarter tech, everyday gadgets and accessories that make life a little easier.',
    image: electronicsImage,
    imageAlt: 'Laptop, headphones, smartphone, smartwatch and wireless earbuds',
    caption: 'Latest gadgets for work, play and more.',
    primaryLabel: 'Shop Electronics',
    secondaryLabel: 'Explore deals',
    benefitOne: 'Curated everyday essentials',
    benefitTwo: 'Secure customer accounts',
    theme: 'electronics',
    icon: Package,
  },
  {
    name: 'Fashion',
    eyebrow: 'Trendy styles for everyone',
    headline: 'Style that speaks,',
    accent: 'your way.',
    description: 'Explore the latest fashion – clothing, footwear, accessories and more for every occasion.',
    image: fashionImage,
    imageAlt: 'Pink fashion dress, handbag, sneakers and folded clothing',
    caption: 'New styles for every season.',
    primaryLabel: 'Shop Fashion',
    secondaryLabel: 'Explore deals',
    benefitOne: 'Curated fashion collections',
    benefitTwo: 'Secure customer accounts',
    theme: 'fashion',
    icon: Shirt,
  },
  {
    name: 'Groceries',
    eyebrow: 'Fresh from the farm',
    headline: 'Daily groceries,',
    accent: 'always fresh.',
    description: 'From fresh fruits & vegetables to pantry staples and household essentials – all in one place.',
    image: groceriesImage,
    imageAlt: 'Fresh vegetables, fruits, pantry jars and groceries',
    caption: 'Farm-fresh picks, delivered to you.',
    primaryLabel: 'Shop Groceries',
    secondaryLabel: 'Explore all',
    benefitOne: 'Fresh & quality assured',
    benefitTwo: 'Sourced with care',
    theme: 'groceries',
    icon: ShoppingBasket,
  },
  {
    name: 'Home & Kitchen',
    eyebrow: 'Make your house a home',
    headline: 'Make room for',
    accent: 'better living.',
    description: 'Find thoughtful home comforts, kitchen favourites and little upgrades for every space.',
    image: homeKitchenImage,
    imageAlt: 'Comfortable living room, home decor and kitchen appliances',
    caption: 'Comfort, function & style – for every room.',
    primaryLabel: 'Shop Home & Kitchen',
    secondaryLabel: 'Explore all',
    benefitOne: 'Curated home essentials',
    benefitTwo: 'Secure customer accounts',
    theme: 'home',
    icon: House,
  },
]

const formatPrice = (price: number) =>
  new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency: 'INR',
    maximumFractionDigits: 2,
  }).format(price)

function HomePage() {
  const { user, isAuthenticated } = useAuth()
  const { data: products, isLoading, isError } = useProducts()
  const { data: categories } = useCategories()

  const profileQuery = useQuery({
    queryKey: accountProfileQueryKey(user?.userId ?? 'unauthenticated'),
    queryFn: phoneVerificationService.getProfile,
    enabled: Boolean(user?.userId),
    staleTime: 30_000,
    retry: 1,
  })

  const availableProducts = (products ?? []).filter((product) => product.availableStock > 0)
  const featuredProducts = availableProducts.slice(0, 4)
  const pricedProducts = availableProducts.filter(
    (product) => Number.isFinite(product.price) && product.price >= 0,
  )
  const minimumPrice = pricedProducts.length
    ? Math.min(...pricedProducts.map((product) => product.price))
    : null
  const maximumPrice = pricedProducts.length
    ? Math.max(...pricedProducts.map((product) => product.price))
    : null

  const actualCategory = (displayName: string) => {
    const match = categories?.find(
      (category) => category.toLowerCase() === displayName.toLowerCase(),
    )
    return match ?? displayName
  }

  const emailVerified = profileQuery.data?.emailVerified
  const phoneVerified = profileQuery.data?.phoneVerified

  return (
    <div className="overflow-hidden bg-[#fbfaff] text-[#17171c]">
      <section
        aria-label="Shop by featured category"
        className="mx-auto grid max-w-[1900px] grid-cols-1 gap-3 px-3 py-3 sm:px-4 lg:grid-cols-2 lg:gap-3 lg:px-4 lg:py-3"
      >
        {promoCategories.map((category, index) => {
          const Icon = category.icon
          const categoryUrl = `/products?category=${encodeURIComponent(actualCategory(category.name))}`

          return (
            <article
              key={category.name}
              className={`shop-hero-card shop-hero-card--${category.theme} relative isolate flex min-h-[330px] overflow-hidden rounded-[1.35rem] border border-white/80 shadow-[0_5px_14px_rgba(31,25,45,0.12)] sm:min-h-[350px] lg:min-h-[345px] xl:min-h-[360px]`}
            >
              <div className="pointer-events-none absolute inset-0 -z-20" />
              <div className="shop-hero-glow pointer-events-none absolute -right-8 top-[-35%] -z-10 h-[115%] w-[62%] rounded-full border border-white/50" />
              <div className="shop-hero-copy relative z-20 flex w-[62%] flex-col items-start px-5 py-6 sm:px-6 sm:py-7 lg:w-[58%] lg:px-6 lg:py-7 xl:px-7">
                <p className="text-[10px] font-extrabold uppercase tracking-[0.2em] sm:text-[11px]">
                  {category.eyebrow}
                </p>
                <h2 className="mt-3 text-[clamp(2rem,3vw,3.15rem)] font-semibold leading-[0.98] tracking-[-0.065em] text-[#17171c]">
                  {category.headline}
                  <span className="mt-0.5 block font-bold italic">{category.accent}</span>
                </h2>
                <p className="mt-3 max-w-[390px] text-[12px] leading-[1.55] text-[#393744] sm:text-[13px] lg:text-[12px] xl:text-[13px]">
                  {category.description}
                </p>

                <div className="mt-5 flex flex-wrap gap-2">
                  <Link
                    to={categoryUrl}
                    className="inline-flex min-h-10 items-center gap-2 rounded-full bg-[#09090c] px-4 py-2 text-[11px] font-bold text-white shadow-[0_5px_12px_rgba(20,18,28,0.18)] transition hover:-translate-y-0.5 hover:bg-[#282631] sm:px-5"
                  >
                    <Icon size={15} />
                    {category.primaryLabel}
                    <ArrowRight size={14} />
                  </Link>
                  <Link
                    to={categoryUrl}
                    className="inline-flex min-h-10 items-center gap-1.5 rounded-full border border-white/90 bg-white/90 px-4 py-2 text-[11px] font-bold text-[#17171c] shadow-sm transition hover:-translate-y-0.5 hover:bg-white sm:px-5"
                  >
                    {category.secondaryLabel}
                    <ArrowRight size={14} />
                  </Link>
                </div>

                <div className="mt-auto flex flex-wrap items-center gap-x-4 gap-y-2 pt-5 text-[10px] font-semibold text-[#3f3c48] sm:text-[11px]">
                  <span className="inline-flex items-center gap-1.5">
                    <CheckCircle2 size={15} className="shrink-0 text-emerald-600" />
                    {category.benefitOne}
                  </span>
                  <span className="inline-flex items-center gap-1.5">
                    <ShieldCheck size={15} className="shrink-0 text-violet-700" />
                    {category.benefitTwo}
                  </span>
                </div>
              </div>

              <div className="shop-hero-art pointer-events-none absolute inset-y-0 right-0 z-0 w-[58%] sm:w-[60%] lg:w-[62%]">
                <img
                  src={category.image}
                  alt={category.imageAlt}
                  className="h-full w-full object-cover object-center"
                />
              </div>

              <div className="pointer-events-none absolute bottom-4 right-[17%] z-20 hidden max-w-[45%] rounded-full border border-white/80 bg-white/90 px-4 py-2 text-center text-[10px] font-semibold text-[#4d4956] shadow-md backdrop-blur sm:block">
                {category.caption}
              </div>

              <div className="pointer-events-none absolute bottom-4 right-4 z-20 flex items-center gap-1.5 rounded-full border border-white/80 bg-white/80 px-2.5 py-2 shadow-md backdrop-blur" aria-hidden="true">
                {[0, 1, 2, 3].map((dot) => (
                  <span
                    key={dot}
                    className={`h-2.5 rounded-full ${dot === index ? 'w-5 bg-[#17171c]' : 'w-2.5 bg-[#c5c1cc]'}`}
                  />
                ))}
              </div>
            </article>
          )
        })}
      </section>

      {/* LIVE PRODUCTS */}
      <section className="bg-white py-12 sm:py-14">
        <div className="mx-auto max-w-[1500px] px-5 sm:px-8 lg:px-10">
          <div className="flex flex-wrap items-end justify-between gap-4">
            <div>
              <p className="text-[10px] font-extrabold uppercase tracking-[0.24em] text-violet-700">From the live catalogue</p>
              <h2 className="mt-2 text-3xl font-bold tracking-[-0.045em] text-[#20202a] sm:text-4xl">Popular picks</h2>
              <p className="mt-2 text-sm text-[#77737f]">A few good things worth discovering.</p>
            </div>
            <Link to="/products" className="inline-flex items-center gap-2 text-sm font-bold text-violet-700 hover:gap-3">Shop the catalogue <ArrowRight size={16} /></Link>
          </div>

          {isLoading && <div className="py-16 text-center text-sm text-[#77737f]">Loading featured products…</div>}
          {isError && <div className="mt-8 rounded-2xl bg-[#f7f5fa] p-8 text-center text-sm text-[#77737f]">The catalogue is temporarily unavailable. Please visit the shop again shortly.</div>}
          {!isLoading && !isError && featuredProducts.length > 0 && <div className="mt-8"><ProductGrid products={featuredProducts} /></div>}
          {!isLoading && !isError && featuredProducts.length === 0 && <div className="mt-8 rounded-2xl bg-[#f7f5fa] p-8 text-center text-sm text-[#77737f]">New products will appear here when they are added to the catalogue.</div>}
        </div>
      </section>

      <section className="mx-auto max-w-[1420px] px-5 py-12 sm:px-8 lg:px-10">
        <div className="rounded-[2rem] bg-[#20202a] px-6 py-7 text-white shadow-[0_20px_55px_rgba(30,25,43,0.15)] sm:px-9 sm:py-9">
          <div className="grid gap-7 md:grid-cols-[1fr_auto] md:items-center">
            <div>
              <p className="text-[10px] font-extrabold uppercase tracking-[0.24em] text-violet-200">A better way to shop</p>
              <h2 className="mt-2 text-2xl font-bold tracking-tight sm:text-3xl">The details matter. Your experience does too.</h2>
              <p className="mt-2 max-w-2xl text-sm leading-6 text-white/60">ShopSphere keeps your catalogue, account and order experience connected in one place.</p>
            </div>
            <Link
              to={isAuthenticated ? '/account' : '/register'}
              className="inline-flex min-h-12 items-center justify-center gap-2 rounded-full bg-white px-6 py-3 text-sm font-bold text-[#20202a] transition hover:bg-violet-100"
            >
              <span>{isAuthenticated ? 'Manage your account' : 'Create your account'}</span>
              <ArrowUpRight size={16} />
            </Link>
          </div>
          {isAuthenticated && (
            <div className="mt-6 flex flex-wrap gap-x-6 gap-y-2 border-t border-white/10 pt-5 text-xs text-white/65">
              <span>Email: {profileQuery.isLoading ? 'Checking…' : profileQuery.isError ? 'Status unavailable' : emailVerified ? 'Verified' : 'Not verified'}</span>
              <span>Phone: {profileQuery.isLoading ? 'Checking…' : profileQuery.isError ? 'Status unavailable' : phoneVerified ? 'Verified' : 'Not verified'}</span>
              <span>Catalogue: {isLoading ? 'Loading…' : `${availableProducts.length} in-stock products`}</span>
            </div>
          )}
          {!isAuthenticated && minimumPrice !== null && maximumPrice !== null && (
            <p className="mt-5 border-t border-white/10 pt-4 text-xs text-white/60">Current catalogue prices: {formatPrice(minimumPrice)} – {formatPrice(maximumPrice)}</p>
          )}
        </div>
      </section>
    </div>
  )
}

export default HomePage
