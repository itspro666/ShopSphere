import {
  ArrowRight,
  ArrowUpRight,
  BadgeCheck,
  BookOpen,
  CheckCircle2,
  Gift,
  Heart,
  House,
  Laptop,
  PackageCheck,
  RotateCcw,
  ShieldCheck,
  Shirt,
  ShoppingBasket,
  Truck,
} from 'lucide-react'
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

import heroProducts from '../../../assets/hero-products.jpg'
import electronicsImage from '../../../assets/collection-electronics.jpg'
import groceriesImage from '../../../assets/collection-groceries.jpg'
import homeKitchenImage from '../../../assets/collection-home-kitchen.jpg'
import fashionImage from '../../../assets/collection-fashion.jpg'

type CategoryCard = {
  name: string
  description: string
  image: string
  className: string
  imageClassName: string
  textClassName: string
}

const categoryCards: CategoryCard[] = [
  {
    name: 'Electronics',
    description: 'Laptops, Mobiles,\nAccessories & more',
    image: electronicsImage,
    className: 'bg-[#252530]',
    imageClassName: 'right-0 top-0 h-full w-[53%] object-cover object-left',
    textClassName: 'text-white',
  },
  {
    name: 'Groceries',
    description: 'Daily essentials,\nfresh & more',
    image: groceriesImage,
    className: 'bg-[#183c24]',
    imageClassName: 'right-0 top-0 h-full w-[55%] object-cover object-left',
    textClassName: 'text-white',
  },
  {
    name: 'Home & Kitchen',
    description: 'Smart living for\nyour home',
    image: homeKitchenImage,
    className: 'bg-[#eadbca]',
    imageClassName: 'right-0 top-0 h-full w-[52%] object-cover object-left',
    textClassName: 'text-[#19171a]',
  },
  {
    name: 'Fashion',
    description: 'Trendy styles for\neveryday',
    image: fashionImage,
    className: 'bg-[#e9c6c8]',
    imageClassName: 'right-0 top-0 h-full w-[54%] object-cover object-left',
    textClassName: 'text-[#19171a]',
  },
]

const categoryShortcuts = [
  { name: 'Electronics', icon: Laptop },
  { name: 'Groceries', icon: ShoppingBasket },
  { name: 'Home & Kitchen', icon: House },
  { name: 'Fashion', icon: Shirt },
  { name: 'Books', icon: BookOpen },
  { name: 'Beauty & Personal Care', icon: Heart },
]

const promises = [
  { title: 'Fast Delivery', description: 'Across India', icon: Truck },
  { title: 'Secure Payments', description: '100% protected', icon: ShieldCheck },
  { title: 'Easy Returns', description: 'Hassle-free', icon: RotateCcw },
  { title: 'Genuine Products', description: 'Verified quality', icon: BadgeCheck },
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
    <div className="overflow-hidden bg-[#fbf9fd] text-[#17171c]">
      {/* HERO â€” same layout, typography, gradients and product composition as the approved reference */}
      <section className="relative isolate overflow-hidden bg-[radial-gradient(ellipse_at_65%_42%,rgba(205,177,245,0.38),transparent_37%),radial-gradient(ellipse_at_18%_90%,rgba(255,218,226,0.48),transparent_34%),linear-gradient(112deg,#fbf9fd_0%,#f1eafa_53%,#fff5f2_100%)]">
        <div className="pointer-events-none absolute -right-28 top-8 -z-10 h-[39rem] w-[39rem] rounded-full border border-white/80" />
        <div className="pointer-events-none absolute right-[8%] top-20 -z-10 h-[30rem] w-[30rem] rounded-full border border-white/70" />

        <div className="mx-auto grid max-w-[1500px] items-center gap-2 px-5 pb-7 pt-12 sm:px-8 sm:pt-14 lg:min-h-[405px] lg:grid-cols-[0.78fr_1.22fr] lg:px-10 lg:pb-5 lg:pt-8">
          <div className="relative z-10 max-w-[610px]">
            <p className="text-[11px] font-extrabold uppercase tracking-[0.28em] text-[#4e4b5b]">
              The everyday marketplace
            </p>
            <h1 className="mt-4 text-[clamp(3.25rem,6.2vw,5.25rem)] font-semibold leading-[0.96] tracking-[-0.075em] text-[#20202a]">
              Find your next
              <span className="mt-1 block bg-gradient-to-r from-violet-600 via-fuchsia-600 to-rose-500 bg-clip-text font-bold italic text-transparent">
                good thing.
              </span>
            </h1>
            <p className="mt-5 max-w-[560px] text-base leading-7 text-[#555361] sm:text-[17px] sm:leading-7">
              Shop the latest in technology, groceries, home essentials, personal care and more â€” all in one place.
            </p>
            <div className="mt-7 flex flex-wrap gap-3">
              <Link
                to="/products"
                className="group inline-flex min-h-[50px] items-center gap-3 rounded-full bg-[#09090c] px-7 py-3.5 text-sm font-bold text-white shadow-[0_12px_28px_rgba(25,22,35,0.2)] transition duration-300 hover:-translate-y-0.5 hover:bg-[#24232d]"
              >
                <PackageCheck size={17} className="text-white" />
                Shop all products
                <ArrowRight size={17} className="text-white transition-transform group-hover:translate-x-1" />
              </Link>
              <Link
                to={`/products?category=${encodeURIComponent(actualCategory('Groceries'))}`}
                className="inline-flex min-h-[50px] items-center gap-2 rounded-full border border-white/90 bg-white/85 px-7 py-3.5 text-sm font-bold text-[#17171c] shadow-sm backdrop-blur transition hover:-translate-y-0.5 hover:bg-white"
              >
                Explore deals <ArrowRight size={16} />
              </Link>
            </div>
            <div className="mt-7 flex flex-wrap items-center gap-x-7 gap-y-2 text-xs font-medium text-[#625f6c]">
              <span className="inline-flex items-center gap-2"><CheckCircle2 size={15} className="text-emerald-600" /> Curated everyday essentials</span>
              <span className="inline-flex items-center gap-2"><ShieldCheck size={15} className="text-violet-600" /> Secure customer accounts</span>
            </div>
          </div>

          <div className="relative mx-auto flex min-h-[285px] w-full max-w-[850px] items-center justify-center sm:min-h-[350px] lg:min-h-[405px]">
            <img
              src={heroProducts}
              alt="Premium laptop and wireless headphones"
              className="relative z-10 h-full max-h-[405px] w-full object-contain object-center"
            />
            
            <div className="absolute bottom-[1%] left-[25%] z-20 rounded-full border border-white/80 bg-white/80 px-5 py-2.5 text-[11px] font-semibold text-[#575362] shadow-lg backdrop-blur-xl">
              Everyday finds, thoughtfully brought together
            </div>
            <div className="absolute bottom-[13%] right-[4%] z-20 hidden items-center gap-2 sm:flex" aria-label="Featured slides">
              <span className="h-2.5 w-2.5 rounded-full bg-[#17171c]" />
              <span className="h-2.5 w-2.5 rounded-full bg-[#b9b5c3]" />
              <span className="h-2.5 w-2.5 rounded-full bg-[#b9b5c3]" />
              <span className="h-2.5 w-2.5 rounded-full bg-[#b9b5c3]" />
            </div>
          </div>
        </div>
      </section>

      {/* CATEGORY SHORTCUTS â€” icons and labels mirror the reference */}
      <section className="mx-auto max-w-[1500px] px-5 pt-1 sm:px-8 lg:px-10">
        <div className="grid grid-cols-3 gap-1 rounded-[1.8rem] border border-white bg-white/80 p-2.5 shadow-[0_15px_50px_rgba(40,32,58,0.07)] backdrop-blur-xl sm:grid-cols-4 lg:grid-cols-7 lg:gap-1.5">
          {categoryShortcuts.map(({ name, icon: Icon }, index) => (
            <Link
              key={name}
              to={`/products?category=${encodeURIComponent(actualCategory(name))}`}
              className={`group flex min-h-[76px] flex-col items-center justify-center gap-2 rounded-[1.1rem] px-2 py-2.5 text-center transition duration-300 ${index === 0 ? 'bg-gradient-to-br from-[#777684] to-[#20202a] text-white shadow-[0_8px_18px_rgba(28,26,38,0.2)]' : 'text-[#17171c] hover:bg-[#f0edf7]'}`}
            >
              <Icon size={23} strokeWidth={1.8} />
              <span className="text-[10px] font-bold leading-4 sm:text-xs">{name}</span>
            </Link>
          ))}
          <Link
            to="/products"
            className="group flex min-h-[76px] flex-col items-center justify-center gap-2 rounded-[1.1rem] px-2 py-2.5 text-center text-[#17171c] transition hover:bg-[#f0edf7]"
          >
            <Gift size={23} strokeWidth={1.8} />
            <span className="inline-flex items-center gap-1 text-[10px] font-bold leading-4 sm:text-xs">More Categories <ArrowRight size={13} /></span>
          </Link>
        </div>
      </section>

      {/* CUSTOMER PROMISES */}
      <section className="mx-auto max-w-[1420px] px-5 py-7 sm:px-8 lg:px-10 lg:py-8">
        <div className="grid grid-cols-2 gap-5 sm:grid-cols-4">
          {promises.map(({ title, description, icon: Icon }, index) => (
            <div key={title} className={`flex items-center justify-center gap-3 ${index > 0 ? 'sm:border-l sm:border-[#dcd8e2] sm:pl-5' : ''}`}>
              <Icon size={27} strokeWidth={1.7} className="shrink-0 text-[#17171c]" />
              <div>
                <h2 className="text-xs font-extrabold text-[#17171c] sm:text-sm">{title}</h2>
                <p className="mt-0.5 text-[10px] leading-4 text-[#77737f] sm:text-xs">{description}</p>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* IMAGE-LED FEATURED COLLECTIONS */}
      <section className="mx-auto max-w-[1500px] px-5 pb-12 sm:px-8 lg:px-10 lg:pb-14">
        <div className="mb-5 flex flex-wrap items-end justify-between gap-4">
          <h2 className="text-[28px] font-extrabold tracking-[-0.055em] text-[#111114] sm:text-[32px]">Featured Collections</h2>
          <Link to="/products" className="inline-flex items-center gap-2 text-xs font-bold text-violet-700 transition hover:gap-3 sm:text-sm">View all collections <ArrowRight size={16} /></Link>
        </div>
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-4">
          {categoryCards.map((card) => (
            <Link
              key={card.name}
              to={`/products?category=${encodeURIComponent(actualCategory(card.name))}`}
              className={`group relative isolate flex min-h-[158px] overflow-hidden rounded-[1.35rem] ${card.className} p-5 shadow-[0_10px_24px_rgba(34,28,47,0.12)] transition duration-300 hover:-translate-y-1 hover:shadow-[0_18px_35px_rgba(34,28,47,0.18)]`}
            >
              <img src={card.image} alt="" aria-hidden="true" className={`absolute z-0 transition duration-500 group-hover:scale-105 ${card.imageClassName}`} />
              <div className={`relative z-10 max-w-[58%] ${card.textClassName}`}>
                <h3 className="text-[17px] font-extrabold leading-5 tracking-[-0.035em]">{card.name}</h3>
                <p className="mt-1.5 whitespace-pre-line text-[11px] leading-[1.35rem] opacity-90">{card.description}</p>
                <span className="mt-3 inline-flex h-7 w-7 items-center justify-center rounded-full bg-white text-[#20202a] transition group-hover:translate-x-1"><ArrowRight size={15} /></span>
              </div>
            </Link>
          ))}
        </div>
      </section>

      {/* LIVE PRODUCTS AND EXISTING ACCOUNT/VERIFICATION FEATURES */}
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

          {isLoading && <div className="py-16 text-center text-sm text-[#77737f]">Loading featured productsâ€¦</div>}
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
              <span className="text-[#20202a]">
                {isAuthenticated ? 'Manage your account' : 'Create your account'}
              </span>
              <ArrowUpRight size={16} className="text-[#20202a]" />
            </Link>
          </div>
          {isAuthenticated && (
              <div className="mt-6 flex flex-wrap gap-x-6 gap-y-2 border-t border-white/10 pt-5 text-xs text-white/65">
                <span>Email: {profileQuery.isLoading ? 'Checkingâ€¦' : profileQuery.isError ? 'Status unavailable' : emailVerified ? 'Verified' : 'Not verified'}</span>
                <span>Phone: {profileQuery.isLoading ? 'Checkingâ€¦' : profileQuery.isError ? 'Status unavailable' : phoneVerified ? 'Verified' : 'Not verified'}</span>
                <span>Catalogue: {isLoading ? 'Loadingâ€¦' : `${availableProducts.length} in-stock products`}</span>
              </div>
          )}
          {!isAuthenticated && minimumPrice !== null && maximumPrice !== null && (
              <p className="mt-5 border-t border-white/10 pt-4 text-xs text-white/60">Current catalogue prices: {formatPrice(minimumPrice)} â€“ {formatPrice(maximumPrice)}</p>
          )}
        </div>
      </section>
    </div>
  )
}

export default HomePage